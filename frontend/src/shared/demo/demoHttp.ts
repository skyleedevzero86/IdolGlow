import type { DemoAccount } from "./demoAccounts";

export type DemoMethod = "GET" | "POST" | "PUT" | "PATCH" | "DELETE";

export type DemoLang = "ko" | "en" | "ja" | "zh";

export type DemoRequest = {
  readonly method: DemoMethod;
  readonly path: string;
  readonly params: Readonly<Record<string, string>>;
  readonly query: URLSearchParams;
  readonly body: unknown;
  readonly formData: FormData | null;
  readonly headers: Headers;
  readonly lang: DemoLang;
  readonly account: DemoAccount | null;
};

export type DemoRoute = {
  readonly method: DemoMethod;
  readonly path: string;
  readonly handle: (request: DemoRequest) => Response | Promise<Response>;
};

const JSON_HEADERS = { "Content-Type": "application/json;charset=UTF-8" };

export function demoJson(payload: unknown, status = 200): Response {
  return new Response(JSON.stringify(payload), {
    status,
    headers: JSON_HEADERS,
  });
}

export function demoNoContent(): Response {
  return new Response(null, { status: 204 });
}

export function demoError(
  status: number,
  errorCode: string,
  message: string,
): Response {
  return demoJson({ status, errorCode, message }, status);
}

export function demoUnauthorized(): Response {
  return demoError(401, "UNAUTHORIZED", "로그인이 필요합니다.");
}

export function demoForbidden(): Response {
  return demoError(403, "FORBIDDEN", "관리자 권한이 필요합니다.");
}

export function demoNotFound(): Response {
  return demoError(404, "NOT_FOUND", "요청한 데이터를 찾을 수 없습니다.");
}

export function demoFile(
  content: BlobPart,
  contentType: string,
  filename: string,
): Response {
  return new Response(new Blob([content], { type: contentType }), {
    status: 200,
    headers: {
      "Content-Type": contentType,
      "Content-Disposition": `attachment; filename="${filename}"`,
    },
  });
}

const csvCell = (cell: unknown): string =>
  `"${String(cell ?? "").replace(/"/g, '""')}"`;

export function demoCsv(
  rows: readonly (readonly unknown[])[],
  filename: string,
  contentType = "text/csv;charset=UTF-8",
): Response {
  const text = rows.map((row) => row.map(csvCell).join(",")).join("\n");
  return demoFile(`﻿${text}`, contentType, filename);
}

export function demoIcs(
  title: string,
  startIso: string,
  filename: string,
): Response {
  const stamp = startIso.replace(/[-:]/g, "").replace(/\.\d+Z$/, "Z");
  const text = [
    "BEGIN:VCALENDAR",
    "VERSION:2.0",
    "PRODID:-//IdolGlow//KO",
    "BEGIN:VEVENT",
    `UID:${stamp}-schedule@idolglow.example.com`,
    `DTSTAMP:${stamp}`,
    `DTSTART:${stamp}`,
    `SUMMARY:${title}`,
    "END:VEVENT",
    "END:VCALENDAR",
  ].join("\r\n");
  return demoFile(text, "text/calendar;charset=UTF-8", filename);
}

export function demoPdf(title: string, filename: string): Response {
  const safeTitle = title.replace(/[^A-Za-z0-9 #._-]/g, "");
  const stream = `BT /F1 14 Tf 20 70 Td (${safeTitle}) Tj ET`;
  const body = [
    "%PDF-1.4",
    "1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj",
    "2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj",
    "3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 320 144]/Contents 4 0 R/Resources<</Font<</F1 5 0 R>>>>>>endobj",
    `4 0 obj<</Length ${stream.length}>>stream`,
    stream,
    "endstream endobj",
    "5 0 obj<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>endobj",
    "trailer<</Root 1 0 R>>",
    "%%EOF",
  ].join("\n");
  return demoFile(body, "application/pdf", filename);
}

const CRC_TABLE: readonly number[] = Array.from({ length: 256 }, (_, index) => {
  let value = index;
  for (let bit = 0; bit < 8; bit += 1) {
    value = value & 1 ? 0xedb88320 ^ (value >>> 1) : value >>> 1;
  }
  return value >>> 0;
});

const crc32 = (bytes: Uint8Array): number => {
  let crc = 0xffffffff;
  for (const byte of bytes) crc = CRC_TABLE[(crc ^ byte) & 0xff] ^ (crc >>> 8);
  return (crc ^ 0xffffffff) >>> 0;
};

type ZipEntry = {
  readonly name: Uint8Array;
  readonly data: Uint8Array;
  readonly crc: number;
  readonly offset: number;
};

const zipHeader = (
  signature: number,
  entry: ZipEntry,
  central: boolean,
): Uint8Array => {
  const size = central ? 46 : 30;
  const view = new DataView(new ArrayBuffer(size));
  view.setUint32(0, signature, true);
  const base = central ? 6 : 4;
  if (central) view.setUint16(4, 20, true);
  view.setUint16(base, 20, true);
  view.setUint16(base + 2, 0x0800, true);
  view.setUint32(base + 10, entry.crc, true);
  view.setUint32(base + 14, entry.data.length, true);
  view.setUint32(base + 18, entry.data.length, true);
  view.setUint16(base + 22, entry.name.length, true);
  if (central) view.setUint32(42, entry.offset, true);
  return new Uint8Array(view.buffer);
};

const storedZip = (
  files: readonly (readonly [string, string])[],
): Uint8Array => {
  const encoder = new TextEncoder();
  const parts: Uint8Array[] = [];
  const entries: ZipEntry[] = [];
  let offset = 0;
  for (const [name, text] of files) {
    const data = encoder.encode(text);
    const entry: ZipEntry = {
      name: encoder.encode(name),
      data,
      crc: crc32(data),
      offset,
    };
    const local = zipHeader(0x04034b50, entry, false);
    parts.push(local, entry.name, data);
    offset += local.length + entry.name.length + data.length;
    entries.push(entry);
  }
  const centralStart = offset;
  for (const entry of entries) {
    const central = zipHeader(0x02014b50, entry, true);
    parts.push(central, entry.name);
    offset += central.length + entry.name.length;
  }
  const end = new DataView(new ArrayBuffer(22));
  end.setUint32(0, 0x06054b50, true);
  end.setUint16(8, entries.length, true);
  end.setUint16(10, entries.length, true);
  end.setUint32(12, offset - centralStart, true);
  end.setUint32(16, centralStart, true);
  parts.push(new Uint8Array(end.buffer));
  const total = new Uint8Array(
    parts.reduce((sum, part) => sum + part.length, 0),
  );
  let cursor = 0;
  for (const part of parts) {
    total.set(part, cursor);
    cursor += part.length;
  }
  return total;
};

const xmlText = (value: unknown): string =>
  String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");

const columnName = (index: number): string => {
  let name = "";
  let current = index + 1;
  while (current > 0) {
    const rest = (current - 1) % 26;
    name = String.fromCharCode(65 + rest) + name;
    current = Math.floor((current - 1) / 26);
  }
  return name;
};

const sheetCell = (
  cell: unknown,
  rowIndex: number,
  columnIndex: number,
): string => {
  const ref = `${columnName(columnIndex)}${rowIndex + 1}`;
  if (typeof cell === "number" && Number.isFinite(cell))
    return `<c r="${ref}"><v>${cell}</v></c>`;
  return `<c r="${ref}" t="inlineStr"><is><t xml:space="preserve">${xmlText(cell)}</t></is></c>`;
};

const sheetXml = (rows: readonly (readonly unknown[])[]): string =>
  `<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>${rows
    .map(
      (row, rowIndex) =>
        `<row r="${rowIndex + 1}">${row.map((cell, columnIndex) => sheetCell(cell, rowIndex, columnIndex)).join("")}</row>`,
    )
    .join("")}</sheetData></worksheet>`;

export const XLSX_CONTENT_TYPE =
  "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

export function demoXlsx(
  rows: readonly (readonly unknown[])[],
  filename: string,
  sheetName = "Sheet1",
): Response {
  const zip = storedZip([
    [
      "[Content_Types].xml",
      '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>',
    ],
    [
      "_rels/.rels",
      '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>',
    ],
    [
      "xl/workbook.xml",
      `<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="${xmlText(sheetName)}" sheetId="1" r:id="rId1"/></sheets></workbook>`,
    ],
    [
      "xl/_rels/workbook.xml.rels",
      '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>',
    ],
    ["xl/worksheets/sheet1.xml", sheetXml(rows)],
  ]);
  return demoFile(zip, XLSX_CONTENT_TYPE, filename);
}

export function readJsonBody<T>(request: DemoRequest): Partial<T> {
  return request.body && typeof request.body === "object"
    ? (request.body as Partial<T>)
    : {};
}

export function queryNumber(
  request: DemoRequest,
  name: string,
  fallback: number,
): number {
  const raw = request.query.get(name);
  const value = raw === null || raw === "" ? Number.NaN : Number(raw);
  return Number.isFinite(value) ? value : fallback;
}

export type DemoOffsetPage<T> = {
  readonly items: readonly T[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
  readonly hasNext: boolean;
};

export function offsetPage<T>(
  items: readonly T[],
  page: number,
  size: number,
): DemoOffsetPage<T> {
  const safeSize = Math.max(1, size);
  const start = Math.max(0, page) * safeSize;
  return {
    items: items.slice(start, start + safeSize),
    page,
    size: safeSize,
    totalElements: items.length,
    totalPages: Math.max(1, Math.ceil(items.length / safeSize)),
    hasNext: start + safeSize < items.length,
  };
}

export type DemoSpringPage<T> = {
  readonly content: readonly T[];
  readonly number: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
  readonly first: boolean;
  readonly last: boolean;
  readonly numberOfElements: number;
  readonly empty: boolean;
};

export function springPage<T>(
  items: readonly T[],
  page: number,
  size: number,
): DemoSpringPage<T> {
  const safeSize = Math.max(1, size);
  const start = Math.max(0, page) * safeSize;
  const content = items.slice(start, start + safeSize);
  return {
    content,
    number: page,
    size: safeSize,
    totalElements: items.length,
    totalPages: Math.max(1, Math.ceil(items.length / safeSize)),
    first: page <= 0,
    last: start + safeSize >= items.length,
    numberOfElements: content.length,
    empty: content.length === 0,
  };
}

export function matchDemoPath(
  pattern: string,
  path: string,
): Record<string, string> | null {
  const patternParts = pattern.split("/").filter(Boolean);
  const pathParts = path.split("/").filter(Boolean);
  const wildcard = patternParts[patternParts.length - 1] === "**";
  if (!wildcard && patternParts.length !== pathParts.length) return null;
  if (wildcard && pathParts.length < patternParts.length - 1) return null;
  const params: Record<string, string> = {};
  for (let index = 0; index < patternParts.length; index += 1) {
    const part = patternParts[index];
    if (part === "**") {
      params.rest = pathParts.slice(index).join("/");
      return params;
    }
    const actual = pathParts[index];
    if (part.startsWith(":")) {
      params[part.slice(1)] = decodeURIComponent(actual);
      continue;
    }
    if (part !== actual) return null;
  }
  return params;
}
