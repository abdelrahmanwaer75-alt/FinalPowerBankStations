"use strict";
document.addEventListener("DOMContentLoaded", () => {
  if (!PBAdmin.requireStaffPage()) return;
  document
    .getElementById("show-form")
    .addEventListener("click", () => {
      document.getElementById("form-card").hidden = false;
    });
  document
    .getElementById("cancel-form")
    .addEventListener("click", () => {
      document.getElementById("form-card").hidden = true;
    });
  document
    .getElementById("pricing-form")
    .addEventListener("submit", createPlan);
  document
    .getElementById("plans")
    .addEventListener("click", activatePlan);
  loadPlans();
});
async function loadPlans() {
  try {
    const plans = await PB.api.admin.pricing();
    document.getElementById("plan-count").textContent =
      `${plans.length} saved plan${plans.length === 1 ? "" : "s"}`;
    document.getElementById("plans").innerHTML =
      plans.length
        ? plans
            .map(
              (p) =>
                `<tr><td><strong>${PBAdmin.esc(p.name)}</strong><small>#${p.id}</small></td><td>${PB.money(p.baseFee)}</td><td>${PB.rateMoney(p.pricePerMinute)} / min</td><td>${p.dailyMaxFee == null ? "No cap" : PB.money(p.dailyMaxFee)}</td><td>${p.freeMinutes} min</td><td><span class="admin-pill ${p.active ? "" : "warning"}">${p.active ? "Active" : "Inactive"}</span></td><td>${p.active ? "—" : `<button class="admin-action secondary" data-activate="${p.id}" type="button">Activate</button>`}</td></tr>`,
            )
            .join("")
        : '<tr><td colspan="7" class="admin-empty">No pricing plans saved.</td></tr>';
  } catch (error) {
    PBAdmin.message(error.message, true);
  }
}
async function createPlan(event) {
  event.preventDefault();
  const daily = document.getElementById("daily-max").value;
  const body = {
    name: document.getElementById("plan-name").value.trim(),
    baseFee: Number(
      document.getElementById("base-fee").value,
    ),
    pricePerMinute: Number(
      document.getElementById("minute-rate").value,
    ),
    dailyMaxFee: daily === "" ? null : Number(daily),
    freeMinutes: Number(
      document.getElementById("free-minutes").value,
    ),
    lateFee: Number(
      document.getElementById("late-fee").value,
    ),
    reservationFee: Number(
      document.getElementById("reservation-fee").value,
    ),
  };
  if (
    body.dailyMaxFee != null &&
    body.dailyMaxFee < body.pricePerMinute
  )
    return PBAdmin.message(
      "Daily maximum cannot be lower than the price per minute.",
      true,
    );
  try {
    await PB.api.admin.createPricing(body);
    event.target.reset();
    document.getElementById("form-card").hidden = true;
    PBAdmin.message(
      "Pricing plan saved. Activate it when ready.",
    );
    await loadPlans();
  } catch (error) {
    PBAdmin.message(error.message, true);
  }
}
async function activatePlan(event) {
  const button = event.target.closest("[data-activate]");
  if (!button) return;
  if (
    !confirm(
      "Activate this plan for new rentals? Existing rentals keep their saved price.",
    )
  )
    return;
  button.disabled = true;
  try {
    await PB.api.admin.activatePricing(
      Number(button.dataset.activate),
    );
    PBAdmin.message("Pricing plan activated.");
    await loadPlans();
  } catch (error) {
    PBAdmin.message(error.message, true);
    button.disabled = false;
  }
}
