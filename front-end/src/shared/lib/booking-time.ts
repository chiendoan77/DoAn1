export const BOOKING_TIME_ZONE = "Asia/Ho_Chi_Minh";
const VIETNAM_OFFSET = "+07:00";

// Value from <input type="datetime-local"> ("YYYY-MM-DDTHH:mm"), read as Vietnam time, to an ISO instant.
export function vietnamInputToIso(value: string): string {
  const withSeconds = value.length === 16 ? `${value}:00` : value;
  return new Date(`${withSeconds}${VIETNAM_OFFSET}`).toISOString();
}

// Vietnam wall-clock time of a date, formatted for <input type="datetime-local">.
export function vietnamInputValue(date: Date): string {
  const parts = new Intl.DateTimeFormat("en-GB", {
    timeZone: BOOKING_TIME_ZONE,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  }).formatToParts(date);
  const part = (type: string) =>
    parts.find((item) => item.type === type)?.value ?? "";
  return `${part("year")}-${part("month")}-${part("day")}T${part("hour")}:${part("minute")}`;
}

export function formatBookingTime(value: string | Date): string {
  const date = typeof value === "string" ? new Date(value) : value;
  return new Intl.DateTimeFormat("vi-VN", {
    timeZone: BOOKING_TIME_ZONE,
    dateStyle: "medium",
    timeStyle: "short",
  }).format(date);
}
