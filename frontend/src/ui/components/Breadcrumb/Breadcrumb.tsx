import { Fragment } from "react";
import { Link } from "react-router-dom";
import { useI18n } from "../../i18n/I18nProvider";
import styles from "./Breadcrumb.module.css";

export type BreadcrumbItem = {
  readonly label: string;
  readonly to?: string;
  readonly lang?: string;
};

type BreadcrumbProps = {
  readonly items: readonly BreadcrumbItem[];
  readonly className?: string;
};

export function Breadcrumb({ items, className }: BreadcrumbProps) {
  const { t } = useI18n();
  const visible = items.filter((item) => item.label.trim().length > 0);
  if (visible.length === 0) return null;
  const lastIndex = visible.length - 1;
  return (
    <nav
      className={[styles.breadcrumb, className].filter(Boolean).join(" ")}
      aria-label={t("common.breadcrumb")}
    >
      {visible.map((item, index) => (
        <Fragment key={`${index}-${item.label}`}>
          {index > 0 ? (
            <span className={styles.separator} aria-hidden="true">
              ›
            </span>
          ) : null}
          {item.to && index < lastIndex ? (
            <Link to={item.to} lang={item.lang}>
              {item.label}
            </Link>
          ) : (
            <span
              className={index === lastIndex ? styles.current : undefined}
              aria-current={index === lastIndex ? "page" : undefined}
              lang={item.lang}
            >
              {item.label}
            </span>
          )}
        </Fragment>
      ))}
    </nav>
  );
}
