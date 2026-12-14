const COLUMN_COUNT = 3;
const BODY_ROW_COUNT = 2;

const rowOf = (cells: readonly string[]): string => `| ${cells.join(" | ")} |`;

export const markdownTableTemplate = (header: string, cell: string): string => {
  const columns = Array.from({ length: COLUMN_COUNT }, (_, index) => index + 1);
  const headerRow = rowOf(columns.map((order) => `${header} ${order}`));
  const dividerRow = rowOf(columns.map(() => "---"));
  const bodyRow = rowOf(columns.map(() => cell));
  const bodyRows = Array.from({ length: BODY_ROW_COUNT }, () => bodyRow);
  return [headerRow, dividerRow, ...bodyRows].join("\n");
};

export const insertMarkdownBlock = (text: string, position: number, block: string): string => {
  const before = text.slice(0, position).trimEnd();
  const after = text.slice(position).trimStart();
  return [before, block, after].filter((part) => part.length > 0).join("\n\n");
};
