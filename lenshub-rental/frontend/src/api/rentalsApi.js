async function parseResponse(res) {
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

export async function fetchHealth() {
  return parseResponse(await fetch("/api/health"));
}

export async function fetchDevices() {
  return parseResponse(await fetch("/api/devices"));
}

export async function fetchRentals({ status = "", date = "", category = "" } = {}) {
  const params = new URLSearchParams();
  if (status) params.set("status", status);
  if (date) params.set("date", date);
  if (category) params.set("category", category);
  const query = params.toString();
  return parseResponse(await fetch(`/api/rentals${query ? `?${query}` : ""}`));
}

export async function pickupRental(id) {
  return parseResponse(
    await fetch(`/api/rentals/${id}/pickup`, {
      method: "POST",
    })
  );
}

export async function createRental(payload) {
  return parseResponse(
    await fetch("/api/rentals", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}
