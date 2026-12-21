import { useEffect, useState } from "react";
import { api } from "../../features/api.js";
import "../styles/avatar.css";

/** Two letters for a name: the first letter of the first two words. */
export function initialsOf(name) {
  const parts = String(name || "")
    .trim()
    .split(/\s+/)
    .filter(Boolean);
  if (!parts.length) return "";
  return parts
    .slice(0, 2)
    .map((word) => word[0].toUpperCase())
    .join("");
}

// One download per photo for the whole page: the header, the dashboard and the
// profile all ask for the same revision and share the object URL.
const loaded = new Map();
const loading = new Map();

function dropAvatarUrls() {
  for (const url of loaded.values()) {
    try {
      URL.revokeObjectURL(url);
    } catch {
      // The browser already released it.
    }
  }
  loaded.clear();
}

export function forgetAvatars() {
  dropAvatarUrls();
  loading.clear();
}

/** The photo as a displayable URL, or null while there is none or it is loading. */
export function useAvatarUrl(version) {
  const [url, setUrl] = useState(() =>
    version ? loaded.get(version) || null : null,
  );

  useEffect(() => {
    if (!version) {
      setUrl(null);
      return undefined;
    }
    if (loaded.has(version)) {
      setUrl(loaded.get(version));
      return undefined;
    }
    let active = true;
    if (!loading.has(version)) {
      loading.set(version, api.customer.avatar.blob());
    }
    loading
      .get(version)
      .then((blob) => {
        const next = URL.createObjectURL(blob);
        loaded.set(version, next);
        loading.delete(version);
        if (active) setUrl(next);
      })
      .catch(() => {
        loading.delete(version);
        if (active) setUrl(null);
      });
    return () => {
      active = false;
    };
  }, [version]);

  return url;
}

/**
 * The customer's photo, or their initials when there is none yet.
 * `size` is the circle's width in pixels.
 */
export default function Avatar({
  name,
  version,
  size = 40,
  className = "",
  label = "",
}) {
  const url = useAvatarUrl(version);
  const classes = `pb-avatar${className ? ` ${className}` : ""}${
    url ? " has-photo" : ""
  }`;
  return (
    <span
      className={classes}
      style={{ "--pb-avatar-size": `${size}px` }}
      role={label ? "img" : undefined}
      aria-label={label || undefined}
      aria-hidden={label ? undefined : "true"}
    >
      {url ? (
        <img src={url} alt="" decoding="async" />
      ) : (
        <span className="pb-avatar-initials" aria-hidden="true">
          {initialsOf(name) || "•"}
        </span>
      )}
    </span>
  );
}
