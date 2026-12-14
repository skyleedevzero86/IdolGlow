export const DEMO_STORAGE_PREFIX = "idolglow-demo-";

const storageKey = (name: string): string => `${DEMO_STORAGE_PREFIX}${name}`;

export function readDemoState<T>(name: string, seed: () => T): T {
  try {
    const raw = window.localStorage.getItem(storageKey(name));
    if (raw) return JSON.parse(raw) as T;
  } catch (error) {
    console.warn("로컬 저장소를 읽지 못해 기본값을 사용합니다", name, error);
  }
  const initial = seed();
  writeDemoState(name, initial);
  return initial;
}

export function writeDemoState<T>(name: string, value: T): void {
  try {
    window.localStorage.setItem(storageKey(name), JSON.stringify(value));
  } catch (error) {
    console.warn("로컬 저장소에 쓰지 못했습니다", name, error);
  }
}

export function updateDemoState<T>(
  name: string,
  seed: () => T,
  update: (current: T) => T,
): T {
  const next = update(readDemoState(name, seed));
  writeDemoState(name, next);
  return next;
}

export function nextDemoId(sequence: string, start = 1000): number {
  const next = readDemoState<number>(`seq-${sequence}`, () => start) + 1;
  writeDemoState(`seq-${sequence}`, next);
  return next;
}

const DATA_VERSION = "2026-12-01-1";
const DATA_VERSION_KEY = "idolglow-local-data-version";

export function ensureDemoDataVersion(): void {
  try {
    if (window.localStorage.getItem(DATA_VERSION_KEY) === DATA_VERSION) return;
    clearDemoStorage();
    window.localStorage.setItem(DATA_VERSION_KEY, DATA_VERSION);
  } catch (error) {
    console.warn("로컬 저장소 버전을 확인하지 못했습니다", error);
  }
}

export function clearDemoStorage(): void {
  const keys: string[] = [];
  try {
    for (let index = 0; index < window.localStorage.length; index += 1) {
      const key = window.localStorage.key(index);
      if (key?.startsWith(DEMO_STORAGE_PREFIX)) keys.push(key);
    }
    for (const key of keys) window.localStorage.removeItem(key);
  } catch (error) {
    console.warn("로컬 저장소를 비우지 못했습니다", error);
  }
}
