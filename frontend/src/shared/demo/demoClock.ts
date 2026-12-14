const DAY_MS = 24 * 60 * 60 * 1000;

const pad = (value: number): string => String(value).padStart(2, "0");

export function demoIso(dayOffset: number, hour = 10, minute = 0): string {
  const base = new Date();
  base.setHours(hour, minute, 0, 0);
  return new Date(base.getTime() + dayOffset * DAY_MS).toISOString();
}

export function demoLocalDateTime(
  dayOffset: number,
  hour = 10,
  minute = 0,
): string {
  const value = new Date(Date.now() + dayOffset * DAY_MS);
  return `${value.getFullYear()}-${pad(value.getMonth() + 1)}-${pad(value.getDate())}T${pad(hour)}:${pad(minute)}:00`;
}

export function demoDate(dayOffset: number): string {
  return demoLocalDateTime(dayOffset).slice(0, 10);
}

export function demoCompactDate(dayOffset: number): string {
  return demoDate(dayOffset).replace(/-/g, "");
}

export function demoLocalDateTimeAfterMinutes(minutes: number): string {
  const value = new Date(Date.now() + minutes * 60 * 1000);
  return `${value.getFullYear()}-${pad(value.getMonth() + 1)}-${pad(value.getDate())}T${pad(value.getHours())}:${pad(value.getMinutes())}:${pad(value.getSeconds())}`;
}
