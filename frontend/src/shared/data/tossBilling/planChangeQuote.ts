export const MIN_CARD_AMOUNT = 100;

export type PlanChangeQuote = {
  readonly periodDays: number;
  readonly remainingDays: number;
  readonly remainingValue: number;
  readonly newAmount: number;
  readonly creditUsed: number;
  readonly cardAmount: number;
  readonly creditAdded: number;
};

const DAY_MS = 86_400_000;

function dayNumber(isoDate: string): number {
  const [year, month, day] = isoDate.slice(0, 10).split('-').map(Number);
  return Date.UTC(year, month - 1, day) / DAY_MS;
}

export function addMonthsToLocalDateTime(value: string, months: number): string {
  const [datePart, timePart = '00:00:00'] = value.split('T');
  const [year, month, day] = datePart.split('-').map(Number);
  const target = new Date(Date.UTC(year, month - 1 + months, 1));
  const lastDay = new Date(Date.UTC(target.getUTCFullYear(), target.getUTCMonth() + 1, 0)).getUTCDate();
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${target.getUTCFullYear()}-${pad(target.getUTCMonth() + 1)}-${pad(Math.min(day, lastDay))}T${timePart}`;
}

export function remainingDays(today: string, periodEnd: string): number {
  return Math.max(0, dayNumber(periodEnd) - dayNumber(today) - 1);
}

export function chargeableAmount(amount: number): number {
  return amount < MIN_CARD_AMOUNT ? 0 : amount;
}

export function quotePlanChange(input: {
  readonly periodStart: string;
  readonly periodEnd: string;
  readonly today: string;
  readonly periodValue: number;
  readonly newAmount: number;
  readonly creditBalance: number;
}): PlanChangeQuote {
  const periodDays = Math.max(1, dayNumber(input.periodEnd) - dayNumber(input.periodStart));
  const remaining = Math.min(remainingDays(input.today, input.periodEnd), periodDays);
  const remainingValue = Math.floor((input.periodValue * remaining) / periodDays);
  const settle = input.newAmount - remainingValue;
  if (settle <= 0) {
    return { periodDays, remainingDays: remaining, remainingValue, newAmount: input.newAmount, creditUsed: 0, cardAmount: 0, creditAdded: -settle };
  }
  const creditUsed = Math.min(input.creditBalance, settle);
  return {
    periodDays,
    remainingDays: remaining,
    remainingValue,
    newAmount: input.newAmount,
    creditUsed,
    cardAmount: chargeableAmount(settle - creditUsed),
    creditAdded: 0,
  };
}
