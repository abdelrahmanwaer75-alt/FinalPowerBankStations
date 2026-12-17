export function observeLeafletSize(map, element) {
  const invalidate = () =>
    map.invalidateSize({
      pan: false,
      debounceMoveend: true,
    });
  const observer =
    typeof ResizeObserver === "undefined"
      ? null
      : new ResizeObserver(invalidate);
  observer?.observe(element);
  const timers = [0, 80, 250, 600].map((delay) =>
    window.setTimeout(invalidate, delay),
  );
  return () => {
    observer?.disconnect();
    timers.forEach(window.clearTimeout);
  };
}
