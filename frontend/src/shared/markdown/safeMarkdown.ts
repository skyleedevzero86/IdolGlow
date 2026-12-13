import { renderIdolGlowMarkdown } from "./idolGlowMarkdown";

const ALLOWED_TAGS = new Set([
  "P",
  "H1",
  "H2",
  "H3",
  "H4",
  "H5",
  "H6",
  "STRONG",
  "EM",
  "CODE",
  "A",
  "IMG",
  "UL",
  "OL",
  "LI",
  "BLOCKQUOTE",
  "TABLE",
  "THEAD",
  "TBODY",
  "TR",
  "TH",
  "TD",
  "SPAN",
  "BR",
]);

const DROP_WITH_CONTENT = new Set([
  "SCRIPT",
  "STYLE",
  "IFRAME",
  "OBJECT",
  "EMBED",
  "TEMPLATE",
  "NOSCRIPT",
  "SVG",
  "MATH",
  "FORM",
  "INPUT",
  "TEXTAREA",
  "SELECT",
  "BUTTON",
  "LINK",
  "META",
  "BASE",
]);

const SAFE_CLASS = /^idol-glow-[a-z0-9-]+$/;
const SAFE_SIZE = /^(auto|contain|\d{1,4}(\.\d+)?(px|%|em|rem)?)$/;
const SAFE_STYLE_PROPS = new Set([
  "width",
  "height",
  "object-fit",
  "font-size",
  "font-weight",
  "line-height",
]);

const isSafeUrl = (value: string, allowData: boolean): boolean => {
  const trimmed = value.trim();
  if (!trimmed) return false;
  if (trimmed.startsWith("/") && !trimmed.startsWith("//")) return true;
  if (trimmed.startsWith("#")) return true;
  if (allowData && /^data:image\/(png|jpe?g|gif|webp);base64,/i.test(trimmed)) {
    return true;
  }
  try {
    const url = new URL(trimmed);
    return (
      url.protocol === "http:" ||
      url.protocol === "https:" ||
      (!allowData && url.protocol === "mailto:")
    );
  } catch {
    return false;
  }
};

const sanitizeStyle = (raw: string): string => {
  const kept: string[] = [];
  for (const part of raw.split(";")) {
    const [prop, ...rest] = part.split(":");
    const name = prop?.trim().toLowerCase();
    const value = rest.join(":").trim().toLowerCase();
    if (!name || !value || !SAFE_STYLE_PROPS.has(name)) continue;
    if (!SAFE_SIZE.test(value) && !/^\d{3}$/.test(value)) continue;
    kept.push(`${name}:${value}`);
  }
  return kept.join(";");
};

const sanitizeClass = (raw: string): string =>
  raw
    .split(/\s+/)
    .filter((name) => SAFE_CLASS.test(name))
    .join(" ");

const sanitizeElement = (element: Element) => {
  const tag = element.tagName.toUpperCase();
  for (const attribute of Array.from(element.attributes)) {
    const name = attribute.name.toLowerCase();
    const value = attribute.value;
    let keep = false;
    if (name === "class") {
      const cleaned = sanitizeClass(value);
      if (cleaned) {
        element.setAttribute("class", cleaned);
        keep = true;
      }
    } else if (name === "style") {
      const cleaned = sanitizeStyle(value);
      if (cleaned) {
        element.setAttribute("style", cleaned);
        keep = true;
      }
    } else if (tag === "A" && name === "href") {
      keep = isSafeUrl(value, false);
    } else if (tag === "A" && name === "target") {
      keep = value === "_blank" || value === "_self";
    } else if (tag === "IMG" && name === "src") {
      keep = isSafeUrl(value, true);
    } else if (tag === "IMG" && name === "alt") {
      keep = true;
    }
    if (!keep && element.hasAttribute(attribute.name)) {
      element.removeAttribute(attribute.name);
    }
  }
  if (tag === "A") {
    element.setAttribute("rel", "noopener noreferrer nofollow");
    if (!element.hasAttribute("target"))
      element.setAttribute("target", "_blank");
  }
  if (tag === "IMG") {
    if (!element.hasAttribute("src")) {
      element.remove();
      return;
    }
    element.setAttribute("loading", "lazy");
  }
};

const sanitizeTree = (root: ParentNode) => {
  for (const node of Array.from(root.childNodes)) {
    if (node.nodeType === Node.COMMENT_NODE) {
      node.remove();
      continue;
    }
    if (node.nodeType !== Node.ELEMENT_NODE) continue;
    const element = node as Element;
    const tag = element.tagName.toUpperCase();
    if (DROP_WITH_CONTENT.has(tag)) {
      element.remove();
      continue;
    }
    sanitizeTree(element);
    if (!ALLOWED_TAGS.has(tag)) {
      element.replaceWith(...Array.from(element.childNodes));
      continue;
    }
    sanitizeElement(element);
  }
};

export function sanitizeMarkdownHtml(html: string): string {
  if (typeof document === "undefined") return "";
  const template = document.createElement("template");
  template.innerHTML = html;
  sanitizeTree(template.content);
  return template.innerHTML;
}

export function renderSafeMarkdown(
  markdown: string | null | undefined,
): string {
  const source = markdown ?? "";
  if (!source.trim()) return "";
  return sanitizeMarkdownHtml(renderIdolGlowMarkdown(source));
}

export function markdownToPlainText(
  markdown: string | null | undefined,
  limit = 140,
): string {
  const text = (markdown ?? "")
    .replace(/!\[[^\]]*\]\([^)]*\)(\{[^}]*\})?/g, " ")
    .replace(/\[([^\]]+)\]\([^)]*\)(\{[^}]*\})?/g, "$1")
    .replace(/\[\[h[1-4]:(.+?)\]\]/gi, "$1")
    .replace(/[#>*`|_-]+/g, " ")
    .replace(/<[^>]*>/g, " ")
    .replace(/\s+/g, " ")
    .trim();
  return text.length > limit ? `${text.slice(0, limit)}…` : text;
}
