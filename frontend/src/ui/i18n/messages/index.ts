import type { UiLang } from "../uiLangStorage";
import { en } from "./en";
import { ja } from "./ja";
import { ko, type MessageKey } from "./ko";
import { zh } from "./zh";

export type { MessageKey };

export const MESSAGES: Record<UiLang, Record<MessageKey, string>> = {
  ko,
  en,
  ja,
  zh,
};
