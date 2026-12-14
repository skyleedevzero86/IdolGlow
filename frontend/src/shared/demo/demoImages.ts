const PALETTE: readonly string[] = ["#3b5b7a", "#2f6f5e", "#8a5a44", "#5b4b8a", "#7a3b4f", "#4a6274"];

const TITLE_WIDTH_RATIO = 0.84;
const AVERAGE_GLYPH_RATIO = 0.6;

const escapeXml = (text: string): string =>
  text.replace(/[<>&"']/g, (char) => `&#${char.charCodeAt(0)};`);

const colorOf = (seed: number): string => PALETTE[Math.abs(seed) % PALETTE.length];

const svgUrl = (svg: string): string => `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`;

const fitTitleSize = (label: string, width: number, height: number): number => {
  const preferred = Math.round(height / 9);
  const fitted = Math.floor((width * TITLE_WIDTH_RATIO) / (Math.max(label.length, 1) * AVERAGE_GLYPH_RATIO));
  return Math.min(preferred, fitted);
};

const titleText = (label: string, width: number, height: number, scale: number): string => {
  if (!label.trim()) return "";
  const size = Math.max(12, Math.round(fitTitleSize(label, width, height) * scale));
  const stroke = Math.max(1, Math.round(size / 14));
  return `<text x="50%" y="50%" fill="#ffffff" stroke="#000000" stroke-width="${stroke}" paint-order="stroke" stroke-linejoin="round" font-family="sans-serif" font-size="${size}" font-weight="700" text-anchor="middle" dominant-baseline="middle">${escapeXml(label)}</text>`;
};

export function demoImage(label: string, seed = 0, width = 800, height = 500, titleScale = 1): string {
  return svgUrl(
    `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}" viewBox="0 0 ${width} ${height}"><rect width="100%" height="100%" fill="${colorOf(seed)}"/>${titleText(label, width, height, titleScale)}</svg>`,
  );
}

export function demoAvatar(initial: string, seed = 0): string {
  return demoImage(initial, seed, 160, 160);
}
