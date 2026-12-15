import { type MouseEvent, type ReactNode, useState } from "react";
import { useI18n } from "../../i18n/I18nProvider";
import styles from "./BillingMainStats.module.css";

export type StatTile = {
  readonly label: string;
  readonly value: string;
  readonly sub?: string;
};

export type ChartItem = {
  readonly key: string;
  readonly label: string;
  readonly value: number;
};

type ChartProps = {
  readonly items: readonly ChartItem[];
  readonly format: (value: number) => string;
  readonly color: string;
  readonly unit: string;
};

type TipState = {
  readonly x: number;
  readonly y: number;
  readonly item: ChartItem;
};

const WIDTH = 640;
const HEIGHT = 220;
const PAD = { t: 16, r: 8, b: 28, l: 44 } as const;
const TICK_RATIOS = [
  { name: "low", ratio: 0 },
  { name: "mid", ratio: 0.5 },
  { name: "high", ratio: 1 },
] as const;

export function StatTiles({ tiles }: { readonly tiles: readonly StatTile[] }) {
  return (
    <div className={styles.tiles}>
      {tiles.map((tile) => (
        <div key={tile.label} className={styles.tile}>
          <span>{tile.label}</span>
          <strong>{tile.value}</strong>
          {tile.sub ? <em>{tile.sub}</em> : null}
        </div>
      ))}
    </div>
  );
}

function useChartTip() {
  const [tip, setTip] = useState<TipState | null>(null);
  const show = (item: ChartItem) => (event: MouseEvent<Element>) =>
    setTip({ x: event.clientX + 12, y: event.clientY + 12, item });
  const showAt = (item: ChartItem, element: Element) => {
    const rect = element.getBoundingClientRect();
    setTip({ x: rect.left, y: rect.top + 12, item });
  };
  return { tip, show, showAt, hide: () => setTip(null) };
}

function ChartTip({
  tip,
  unit,
  format,
}: {
  readonly tip: TipState | null;
  readonly unit: string;
  readonly format: (value: number) => string;
}) {
  if (!tip) {
    return null;
  }
  return (
    <div className={styles.chartTip} style={{ left: tip.x, top: tip.y }}>
      <strong>{tip.item.label}</strong>
      <br />
      {unit} {format(tip.item.value)}
    </div>
  );
}

function ChartTable({ items, format, unit }: ChartProps) {
  const { t } = useI18n();
  return (
    <details className={styles.chartTable}>
      <summary>{t("billingStats.chart.asTable")}</summary>
      <table className={styles.table}>
        <thead>
          <tr>
            <th>{t("billingStats.chart.category")}</th>
            <th>{unit}</th>
          </tr>
        </thead>
        <tbody>
          {items.map((item) => (
            <tr key={item.key}>
              <td>{item.label}</td>
              <td>{format(item.value)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </details>
  );
}

function ChartFrame({
  children,
  props,
}: { readonly children: ReactNode; readonly props: ChartProps }) {
  return (
    <div>
      {children}
      <ChartTable {...props} />
    </div>
  );
}

export function ColumnChart(props: ChartProps) {
  const { items, format, color, unit } = props;
  const { tip, show, showAt, hide } = useChartTip();
  const max = Math.max(...items.map((item) => item.value), 1);
  const innerHeight = HEIGHT - PAD.t - PAD.b;
  const step = (WIDTH - PAD.l - PAD.r) / Math.max(items.length, 1);
  const barWidth = Math.min(40, step * 0.55);
  const ticks = TICK_RATIOS.map((tick) => ({
    name: tick.name,
    value: Math.round(max * tick.ratio),
  })).filter(
    (tick, index, all) =>
      all.findIndex((other) => other.value === tick.value) === index,
  );
  const last = items[items.length - 1];
  const yOf = (value: number) =>
    PAD.t + innerHeight - (value / max) * innerHeight;
  return (
    <ChartFrame props={props}>
      <svg
        viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
        className={styles.chart}
        role="img"
        aria-label={unit}
      >
        {ticks.map((tick) => (
          <g key={tick.name}>
            <line
              x1={PAD.l}
              x2={WIDTH - PAD.r}
              y1={yOf(tick.value)}
              y2={yOf(tick.value)}
              className={styles.chartGrid}
            />
            <text
              x={PAD.l - 8}
              y={yOf(tick.value) + 4}
              className={styles.chartAxis}
              textAnchor="end"
            >
              {format(tick.value)}
            </text>
          </g>
        ))}
        {items.map((item, index) => {
          const barHeight = Math.max(
            (item.value / max) * innerHeight,
            item.value ? 2 : 0,
          );
          const x = PAD.l + step * index + (step - barWidth) / 2;
          const y = PAD.t + innerHeight - barHeight;
          return (
            <g key={item.key}>
              <path
                d={`M${x},${y + barHeight} V${y + 4} q0,-4 4,-4 h${barWidth - 8} q4,0 4,4 V${y + barHeight} Z`}
                fill={color}
              />
              <rect
                x={PAD.l + step * index}
                y={PAD.t}
                width={step}
                height={innerHeight}
                className={styles.chartHit}
                tabIndex={0}
                onMouseMove={show(item)}
                onMouseLeave={hide}
                onFocus={(event) => showAt(item, event.currentTarget)}
                onBlur={hide}
              />
              <text
                x={PAD.l + step * index + step / 2}
                y={HEIGHT - 8}
                className={styles.chartAxis}
                textAnchor="middle"
              >
                {item.label}
              </text>
            </g>
          );
        })}
        {last ? (
          <text
            x={PAD.l + step * (items.length - 1) + step / 2}
            y={yOf(last.value) - 6}
            className={styles.chartValue}
            textAnchor="middle"
          >
            {format(last.value)}
          </text>
        ) : null}
      </svg>
      <ChartTip tip={tip} unit={unit} format={format} />
    </ChartFrame>
  );
}

export function HBarChart(props: ChartProps) {
  const { items, format, color, unit } = props;
  const { tip, show, showAt, hide } = useChartTip();
  const max = Math.max(...items.map((item) => item.value), 1);
  return (
    <ChartFrame props={props}>
      <div className={styles.hbars} role="img" aria-label={unit}>
        {items.map((item) => (
          <div
            key={item.key}
            className={styles.hbar}
            tabIndex={0}
            onMouseMove={show(item)}
            onMouseLeave={hide}
            onFocus={(event) => showAt(item, event.currentTarget)}
            onBlur={hide}
          >
            <span className={styles.hbarLabel}>{item.label}</span>
            <span className={styles.hbarTrack}>
              <span
                className={styles.hbarFill}
                style={{
                  width: `${(item.value / max) * 100}%`,
                  background: color,
                }}
              />
            </span>
            <span className={styles.hbarValue}>{format(item.value)}</span>
          </div>
        ))}
      </div>
      <ChartTip tip={tip} unit={unit} format={format} />
    </ChartFrame>
  );
}

export function percentText(part: number, total: number): string {
  return total ? `${Math.round((part / total) * 1000) / 10}%` : "-";
}
