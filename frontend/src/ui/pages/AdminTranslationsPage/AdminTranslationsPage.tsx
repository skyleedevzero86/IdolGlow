import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { useAuth } from "../../../auth/AuthContext";
import { apiErrorMessage } from "../../../shared/data/apiClient";
import {
  TRANSLATION_LOCALE_LABELS,
  TRANSLATION_STATUSES,
  TRANSLATION_STATUS_LABELS,
  TRANSLATION_TYPES,
  TRANSLATION_TYPE_LABELS,
  addGlossaryTerm,
  approveTranslation,
  deleteGlossaryTerm,
  editTranslation,
  fetchAdminTranslation,
  fetchAdminTranslations,
  fetchGlossary,
  fetchTranslationSummary,
  requeueTranslation,
  type AdminTranslationRow,
  type GlossaryMode,
  type GlossaryTerm,
  type TranslationStatus,
  type TranslationSummaryRow,
} from "../../../shared/data/adminTranslationApi";
import type { TranslationContentType } from "../../../shared/data/contentTranslationApi";
import { AdminMarketingShell } from "../AdminMarketingPage/AdminMarketingShell";
import styles from "./AdminTranslationsPage.module.css";

const PAGE_SIZE = 20;
const MESSAGE_MS = 2600;
const PREVIEW_CHARS = 80;
const TARGET_LOCALES = ["en", "ja", "zh"] as const;

type Tab = "review" | "summary" | "glossary";

const TABS: ReadonlyArray<{ readonly id: Tab; readonly label: string }> = [
  { id: "review", label: "번역 검수" },
  { id: "summary", label: "번역 현황" },
  { id: "glossary", label: "용어집" },
];

const localeLabel = (locale: string): string =>
  locale === "*" ? "전체 언어" : TRANSLATION_LOCALE_LABELS[locale] ?? locale;

const preview = (text: string | undefined): string => {
  const flat = (text ?? "").replace(/\s+/g, " ").trim();
  return flat.length > PREVIEW_CHARS ? `${flat.slice(0, PREVIEW_CHARS)}…` : flat;
};

const countByStatus = (rows: readonly TranslationSummaryRow[], status: TranslationStatus): number =>
  rows.filter((row) => row.status === status).reduce((sum, row) => sum + row.count, 0);

export function AdminTranslationsPage() {
  const { accessToken } = useAuth();
  const [tab, setTab] = useState<Tab>("review");
  const [summary, setSummary] = useState<readonly TranslationSummaryRow[]>([]);
  const [summaryLoading, setSummaryLoading] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const loadSummary = useCallback(async () => {
    if (!accessToken) return;
    setSummaryLoading(true);
    try {
      setSummary(await fetchTranslationSummary(accessToken));
    } catch (loadError) {
      setError(apiErrorMessage(loadError, "번역 현황을 불러오지 못했습니다."));
    } finally {
      setSummaryLoading(false);
    }
  }, [accessToken]);

  useEffect(() => {
    void loadSummary();
  }, [loadSummary]);

  useEffect(() => {
    if (!message) return;
    const timer = window.setTimeout(() => setMessage(null), MESSAGE_MS);
    return () => window.clearTimeout(timer);
  }, [message]);

  const statValue = (status: TranslationStatus): string =>
    summaryLoading ? "…" : countByStatus(summary, status).toLocaleString();

  return (
    <AdminMarketingShell
      currentPath="/admin/translations"
      title="번역 관리"
      description="자동 번역 결과를 검수해 승인하거나 직접 고쳐 노출합니다. 공지·이벤트·상품·트렌드 기사는 검수 후에만 노출되고, 게시글·댓글은 점검을 통과하면 바로 노출됩니다."
      stats={[
        { label: "검수 대기", value: statValue("REVIEW") },
        { label: "실패", value: statValue("FAILED") },
        { label: "번역 대기", value: statValue("PENDING") },
        { label: "노출 중", value: statValue("VISIBLE") },
      ]}
    >
      <div className={styles.tabs} role="tablist" aria-label="번역 관리 메뉴">
        {TABS.map((item) => (
          <button
            key={item.id}
            type="button"
            role="tab"
            aria-selected={tab === item.id}
            className={`${styles.tab} ${tab === item.id ? styles.tabActive : ""}`}
            onClick={() => setTab(item.id)}
          >
            {item.label}
          </button>
        ))}
      </div>
      {message ? (
        <p className={styles.message} aria-live="polite">
          {message}
        </p>
      ) : null}
      {error ? (
        <p className={styles.error} role="alert">
          {error}
        </p>
      ) : null}
      {accessToken && tab === "review" ? (
        <ReviewTab
          accessToken={accessToken}
          onMessage={setMessage}
          onError={setError}
          onChanged={() => void loadSummary()}
        />
      ) : null}
      {tab === "summary" ? (
        <SummaryTab rows={summary} loading={summaryLoading} onReload={() => void loadSummary()} />
      ) : null}
      {accessToken && tab === "glossary" ? (
        <GlossaryTab accessToken={accessToken} onMessage={setMessage} onError={setError} />
      ) : null}
    </AdminMarketingShell>
  );
}

type FeedbackProps = {
  readonly accessToken: string;
  readonly onMessage: (message: string) => void;
  readonly onError: (error: string | null) => void;
};

function ReviewTab({
  accessToken,
  onMessage,
  onError,
  onChanged,
}: FeedbackProps & { readonly onChanged: () => void }) {
  const [status, setStatus] = useState<TranslationStatus>("REVIEW");
  const [type, setType] = useState<TranslationContentType | null>(null);
  const [page, setPage] = useState(0);
  const [items, setItems] = useState<readonly AdminTranslationRow[]>([]);
  const [loading, setLoading] = useState(false);
  const [selected, setSelected] = useState<AdminTranslationRow | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    onError(null);
    try {
      setItems(await fetchAdminTranslations(accessToken, status, type, page, PAGE_SIZE));
    } catch (loadError) {
      setItems([]);
      onError(apiErrorMessage(loadError, "번역 목록을 불러오지 못했습니다."));
    } finally {
      setLoading(false);
    }
  }, [accessToken, status, type, page, onError]);

  useEffect(() => {
    void load();
  }, [load]);

  const open = async (id: number) => {
    onError(null);
    try {
      setSelected(await fetchAdminTranslation(accessToken, id));
    } catch (openError) {
      onError(apiErrorMessage(openError, "번역 상세를 불러오지 못했습니다."));
    }
  };

  const afterAction = (updated: AdminTranslationRow, text: string) => {
    onMessage(text);
    setSelected(null);
    setItems((current) => current.filter((item) => item.id !== updated.id));
    onChanged();
  };

  return (
    <section className={styles.panel}>
      <header className={styles.panelHead}>
        <h2>번역 목록</h2>
        <div className={styles.filters}>
          <label className={styles.filter}>
            <span>상태</span>
            <select
              value={status}
              onChange={(event) => {
                setStatus(event.target.value as TranslationStatus);
                setPage(0);
                setSelected(null);
              }}
            >
              {TRANSLATION_STATUSES.map((value) => (
                <option key={value} value={value}>
                  {TRANSLATION_STATUS_LABELS[value]}
                </option>
              ))}
            </select>
          </label>
          <label className={styles.filter}>
            <span>종류</span>
            <select
              value={type ?? ""}
              onChange={(event) => {
                setType((event.target.value || null) as TranslationContentType | null);
                setPage(0);
                setSelected(null);
              }}
            >
              <option value="">전체</option>
              {TRANSLATION_TYPES.map((value) => (
                <option key={value} value={value}>
                  {TRANSLATION_TYPE_LABELS[value]}
                </option>
              ))}
            </select>
          </label>
          <button type="button" className={styles.ghostButton} onClick={() => void load()} disabled={loading}>
            새로고침
          </button>
        </div>
      </header>
      {loading && items.length === 0 ? <p className={styles.status}>번역 목록을 불러오는 중입니다.</p> : null}
      {!loading && items.length === 0 ? <p className={styles.status}>이 상태의 번역이 없습니다.</p> : null}
      {items.length > 0 ? (
        <div className={styles.tableWrap}>
          <table className={styles.table}>
            <thead>
              <tr>
                <th scope="col">번호</th>
                <th scope="col">종류</th>
                <th scope="col">번역 미리보기</th>
                <th scope="col">언어</th>
                <th scope="col">점검 메모</th>
                <th scope="col">시도</th>
                <th scope="col">신고</th>
                <th scope="col">처리</th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => (
                <tr key={item.id} className={selected?.id === item.id ? styles.selectedRow : undefined}>
                  <td className={styles.countCell}>{item.id}</td>
                  <td>
                    <span className={styles.tag}>{TRANSLATION_TYPE_LABELS[item.type]}</span>
                    <span className={styles.subtle}>{item.key}</span>
                  </td>
                  <td>{preview(Object.values(item.fields)[0]) || <span className={styles.subtle}>아직 없음</span>}</td>
                  <td>{localeLabel(item.locale)}</td>
                  <td className={styles.notes}>{item.checkNotes ?? "-"}</td>
                  <td className={styles.countCell}>{item.attempts}</td>
                  <td className={styles.countCell}>{item.reportCount}</td>
                  <td>
                    <button type="button" className={styles.ghostButton} onClick={() => void open(item.id)}>
                      열기
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      <div className={styles.pager}>
        <button
          type="button"
          className={styles.ghostButton}
          disabled={page === 0 || loading}
          onClick={() => setPage((current) => Math.max(0, current - 1))}
        >
          이전
        </button>
        <span className={styles.subtle}>{page + 1}쪽</span>
        <button
          type="button"
          className={styles.ghostButton}
          disabled={items.length < PAGE_SIZE || loading}
          onClick={() => setPage((current) => current + 1)}
        >
          다음
        </button>
      </div>
      {selected ? (
        <TranslationEditor
          key={selected.id}
          row={selected}
          accessToken={accessToken}
          onClose={() => setSelected(null)}
          onDone={afterAction}
          onError={onError}
        />
      ) : null}
    </section>
  );
}

function TranslationEditor({
  row,
  accessToken,
  onClose,
  onDone,
  onError,
}: {
  readonly row: AdminTranslationRow;
  readonly accessToken: string;
  readonly onClose: () => void;
  readonly onDone: (updated: AdminTranslationRow, message: string) => void;
  readonly onError: (error: string | null) => void;
}) {
  const fieldNames = useMemo(
    () => Array.from(new Set([...Object.keys(row.source), ...Object.keys(row.fields)])),
    [row],
  );
  const [draft, setDraft] = useState<Record<string, string>>(() =>
    Object.fromEntries(fieldNames.map((name) => [name, row.fields[name] ?? ""])),
  );
  const [busy, setBusy] = useState(false);
  const sourceMissing = Object.keys(row.source).length === 0;

  const run = async (action: () => Promise<AdminTranslationRow>, done: string, failed: string) => {
    setBusy(true);
    onError(null);
    try {
      onDone(await action(), done);
    } catch (actionError) {
      onError(apiErrorMessage(actionError, failed));
    } finally {
      setBusy(false);
    }
  };

  const handleSave = () => {
    const empty = fieldNames.filter((name) => !draft[name]?.trim());
    if (empty.length > 0) {
      onError(`비어 있는 항목이 있습니다: ${empty.join(", ")}`);
      return;
    }
    void run(() => editTranslation(accessToken, row.id, draft), "직접 수정한 번역을 노출했습니다.", "번역을 저장하지 못했습니다.");
  };

  const handleRequeue = () => {
    if (!window.confirm(`#${row.id} 번역을 다시 번역 대기열에 넣을까요?`)) return;
    void run(() => requeueTranslation(accessToken, row.id), "다시 번역하도록 대기열에 넣었습니다.", "대기열에 넣지 못했습니다.");
  };

  return (
    <section className={styles.editor} aria-label={`#${row.id} 번역 검수`}>
      <header className={styles.panelHead}>
        <h3>
          #{row.id} · {TRANSLATION_TYPE_LABELS[row.type]} · {localeLabel(row.locale)} ·{" "}
          {TRANSLATION_STATUS_LABELS[row.status]}
        </h3>
        <button type="button" className={styles.ghostButton} onClick={onClose}>
          닫기
        </button>
      </header>
      <p className={styles.subtle}>
        키 {row.key} · 방식 {row.origin ?? "-"} · 모델 {row.model ?? "-"} · 프롬프트 {row.promptVersion ?? "-"}
      </p>
      {row.checkNotes ? <p className={styles.notesBox}>점검 메모: {row.checkNotes}</p> : null}
      {sourceMissing ? <p className={styles.error}>원문을 찾지 못했습니다. 원문이 삭제되었거나 숨김 상태일 수 있습니다.</p> : null}
      {fieldNames.map((name) => (
        <div key={name} className={styles.fieldRow}>
          <div className={styles.fieldColumn}>
            <span className={styles.fieldLabel}>원문 · {name}</span>
            <pre className={styles.sourceText} lang="ko">
              {row.source[name] ?? ""}
            </pre>
          </div>
          <label className={styles.fieldColumn}>
            <span className={styles.fieldLabel}>번역 · {name}</span>
            <textarea
              className={styles.textarea}
              lang={row.locale}
              value={draft[name] ?? ""}
              onChange={(event) => setDraft((current) => ({ ...current, [name]: event.target.value }))}
            />
          </label>
        </div>
      ))}
      <div className={styles.actions}>
        {row.status === "REVIEW" ? (
          <button
            type="button"
            className={styles.primaryButton}
            disabled={busy}
            onClick={() =>
              void run(() => approveTranslation(accessToken, row.id), "번역을 승인해 노출했습니다.", "번역을 승인하지 못했습니다.")
            }
          >
            그대로 승인
          </button>
        ) : null}
        <button type="button" className={styles.primaryButton} disabled={busy || sourceMissing} onClick={handleSave}>
          수정 후 노출
        </button>
        <button type="button" className={styles.dangerButton} disabled={busy} onClick={handleRequeue}>
          다시 번역
        </button>
      </div>
    </section>
  );
}

function SummaryTab({
  rows,
  loading,
  onReload,
}: {
  readonly rows: readonly TranslationSummaryRow[];
  readonly loading: boolean;
  readonly onReload: () => void;
}) {
  const groups = useMemo(() => {
    const map = new Map<string, { type: TranslationContentType; locale: string; counts: Partial<Record<TranslationStatus, number>> }>();
    for (const row of rows) {
      const id = `${row.type}:${row.locale}`;
      const entry = map.get(id) ?? { type: row.type, locale: row.locale, counts: {} };
      entry.counts[row.status] = (entry.counts[row.status] ?? 0) + row.count;
      map.set(id, entry);
    }
    return Array.from(map.values()).sort(
      (left, right) =>
        TRANSLATION_TYPES.indexOf(left.type) - TRANSLATION_TYPES.indexOf(right.type) ||
        left.locale.localeCompare(right.locale),
    );
  }, [rows]);

  return (
    <section className={styles.panel}>
      <header className={styles.panelHead}>
        <h2>종류·언어별 현황</h2>
        <button type="button" className={styles.ghostButton} onClick={onReload} disabled={loading}>
          새로고침
        </button>
      </header>
      {loading && groups.length === 0 ? <p className={styles.status}>번역 현황을 불러오는 중입니다.</p> : null}
      {!loading && groups.length === 0 ? <p className={styles.status}>아직 번역 기록이 없습니다.</p> : null}
      {groups.length > 0 ? (
        <div className={styles.tableWrap}>
          <table className={styles.table}>
            <thead>
              <tr>
                <th scope="col">종류</th>
                <th scope="col">언어</th>
                {TRANSLATION_STATUSES.map((status) => (
                  <th key={status} scope="col">
                    {TRANSLATION_STATUS_LABELS[status]}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {groups.map((group) => (
                <tr key={`${group.type}:${group.locale}`}>
                  <td>{TRANSLATION_TYPE_LABELS[group.type]}</td>
                  <td>{localeLabel(group.locale)}</td>
                  {TRANSLATION_STATUSES.map((status) => (
                    <td key={status} className={styles.countCell}>
                      {(group.counts[status] ?? 0).toLocaleString()}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
    </section>
  );
}

function GlossaryTab({ accessToken, onMessage, onError }: FeedbackProps) {
  const [terms, setTerms] = useState<readonly GlossaryTerm[]>([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [sourceTerm, setSourceTerm] = useState("");
  const [mode, setMode] = useState<GlossaryMode>("KEEP");
  const [locale, setLocale] = useState<string>("en");
  const [targetTerm, setTargetTerm] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setTerms(await fetchGlossary(accessToken));
    } catch (loadError) {
      onError(apiErrorMessage(loadError, "용어집을 불러오지 못했습니다."));
    } finally {
      setLoading(false);
    }
  }, [accessToken, onError]);

  useEffect(() => {
    void load();
  }, [load]);

  const handleAdd = async (event: FormEvent) => {
    event.preventDefault();
    if (!sourceTerm.trim()) return onError("원문 용어를 입력해 주세요.");
    if (mode === "FIXED" && !targetTerm.trim()) return onError("고정 번역어를 입력해 주세요.");
    setBusy(true);
    onError(null);
    try {
      const added = await addGlossaryTerm(accessToken, {
        sourceTerm: sourceTerm.trim(),
        mode,
        locale: mode === "FIXED" ? locale : null,
        targetTerm: mode === "FIXED" ? targetTerm.trim() : null,
      });
      setTerms((current) => [...current, added]);
      setSourceTerm("");
      setTargetTerm("");
      onMessage("용어를 추가했습니다. 다음 번역부터 적용됩니다.");
    } catch (addError) {
      onError(apiErrorMessage(addError, "용어를 추가하지 못했습니다."));
    } finally {
      setBusy(false);
    }
  };

  const handleDelete = async (term: GlossaryTerm) => {
    if (!window.confirm(`「${term.sourceTerm}」 용어를 삭제할까요?`)) return;
    setBusy(true);
    onError(null);
    try {
      await deleteGlossaryTerm(accessToken, term.id);
      setTerms((current) => current.filter((item) => item.id !== term.id));
      onMessage("용어를 삭제했습니다.");
    } catch (deleteError) {
      onError(apiErrorMessage(deleteError, "용어를 삭제하지 못했습니다."));
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className={styles.panel}>
      <header className={styles.panelHead}>
        <h2>용어집</h2>
        <button type="button" className={styles.ghostButton} onClick={() => void load()} disabled={loading}>
          새로고침
        </button>
      </header>
      <p className={styles.subtle}>
        그대로 두기: 아이돌·그룹·브랜드 이름처럼 번역하지 않고 원문 그대로 남길 말. 고정 번역: 언어별로 항상 같은 말로 옮길 용어.
      </p>
      <form className={styles.glossaryForm} onSubmit={(event) => void handleAdd(event)}>
        <label className={styles.filter}>
          <span>원문 용어</span>
          <input value={sourceTerm} maxLength={100} onChange={(event) => setSourceTerm(event.target.value)} />
        </label>
        <label className={styles.filter}>
          <span>방식</span>
          <select value={mode} onChange={(event) => setMode(event.target.value as GlossaryMode)}>
            <option value="KEEP">그대로 두기</option>
            <option value="FIXED">고정 번역</option>
          </select>
        </label>
        {mode === "FIXED" ? (
          <>
            <label className={styles.filter}>
              <span>언어</span>
              <select value={locale} onChange={(event) => setLocale(event.target.value)}>
                {TARGET_LOCALES.map((value) => (
                  <option key={value} value={value}>
                    {localeLabel(value)}
                  </option>
                ))}
              </select>
            </label>
            <label className={styles.filter}>
              <span>번역어</span>
              <input value={targetTerm} maxLength={100} onChange={(event) => setTargetTerm(event.target.value)} />
            </label>
          </>
        ) : null}
        <button type="submit" className={styles.primaryButton} disabled={busy}>
          추가
        </button>
      </form>
      {loading && terms.length === 0 ? <p className={styles.status}>용어집을 불러오는 중입니다.</p> : null}
      {!loading && terms.length === 0 ? <p className={styles.status}>등록된 용어가 없습니다.</p> : null}
      {terms.length > 0 ? (
        <div className={styles.tableWrap}>
          <table className={styles.table}>
            <thead>
              <tr>
                <th scope="col">원문 용어</th>
                <th scope="col">방식</th>
                <th scope="col">언어</th>
                <th scope="col">번역어</th>
                <th scope="col">처리</th>
              </tr>
            </thead>
            <tbody>
              {terms.map((term) => (
                <tr key={term.id}>
                  <td lang="ko">{term.sourceTerm}</td>
                  <td>{term.mode === "KEEP" ? "그대로 두기" : "고정 번역"}</td>
                  <td>{localeLabel(term.locale)}</td>
                  <td>{term.targetTerm ?? "-"}</td>
                  <td>
                    <button
                      type="button"
                      className={styles.dangerButton}
                      disabled={busy}
                      onClick={() => void handleDelete(term)}
                    >
                      삭제
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
    </section>
  );
}

export default AdminTranslationsPage;
