import { useEffect, useState } from "react";
import { api } from "../../api.js";

/**
 * One rental by id. Nothing is requested until the visitor is signed in and
 * the id is real, so a signed-out visit does not fire a 401.
 */
export function useRental(rentalId, signedIn) {
  const [rental, setRental] = useState(null);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(Boolean(rentalId));

  useEffect(() => {
    let cancelled = false;
    if (!signedIn || !rentalId) {
      setLoading(false);
      return () => {};
    }
    setLoading(true);
    api.rentals
      .get(rentalId)
      .then((data) => {
        if (!cancelled) setRental(data);
      })
      .catch((cause) => {
        if (!cancelled) setError(cause.message);
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [rentalId, signedIn]);

  return { rental, error, loading };
}
