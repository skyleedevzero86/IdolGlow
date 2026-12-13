import { useMemo, useRef, useState, type ChangeEvent, type CompositionEvent, type KeyboardEvent } from 'react';
import { renderIdolGlowMarkdown } from '../../../shared/markdown/idolGlowMarkdown';
import styles from './MarkdownEditorField.module.css';
import { useI18n } from '../../i18n/I18nProvider';

const TAG_FORBIDDEN_PATTERN = /[^0-9A-Za-z가-힣_\-\s]/g;
const TAG_HAS_FORBIDDEN_PATTERN = /[^0-9A-Za-z가-힣_\-\s]/;

const normalizeTagText = (rawValue: string): { readonly value: string; readonly hadForbiddenChar: boolean } => {
  const hadForbiddenChar = TAG_HAS_FORBIDDEN_PATTERN.test(rawValue);
  const value = rawValue
    .replace(TAG_FORBIDDEN_PATTERN, '')
    .replace(/\s+/g, ' ')
    .trimStart();
  return { value, hadForbiddenChar };
};

export const formatTagLabel = (tag: string): string => tag.replace(/_/g, ' ');

const parseTagList = (tagsValue: string | undefined): string[] => {
  if (!tagsValue) {
    return [];
  }
  return Array.from(
    new Set(
      tagsValue
        .split(/[\s,]+/)
        .map(item => item.trim().replace(/^#/, ''))
        .filter(Boolean),
    ),
  );
};

interface MarkdownEditorFieldProps {
  readonly label: string;
  readonly value: string;
  readonly onChange: (value: string) => void;
  readonly placeholder?: string;
  readonly minHeight?: number;
  readonly tagsValue?: string;
  readonly onTagsChange?: (value: string) => void;
  readonly tagsPlaceholder?: string;
  readonly onUploadImage?: (file: File) => Promise<string>;
  readonly showPreview?: boolean;
}

export function MarkdownEditorField({
  label,
  value,
  onChange,
  placeholder,
  minHeight = 320,
  tagsValue,
  onTagsChange,
  tagsPlaceholder,
  onUploadImage,
  showPreview = true,
}: MarkdownEditorFieldProps) {
  const { t } = useI18n();
  const tagsPlaceholderText = tagsPlaceholder ?? t('editor.tagsPlaceholder');
  const previewHtml = renderIdolGlowMarkdown(value);
  const textareaRef = useRef<HTMLTextAreaElement | null>(null);
  const imageInputRef = useRef<HTMLInputElement | null>(null);
  const tagComposingRef = useRef(false);
  const [uploading, setUploading] = useState(false);
  const [tagsError, setTagsError] = useState<string | null>(null);
  const [selectedImageAlign, setSelectedImageAlign] = useState<'left' | 'center' | 'right'>('center');
  const [selectedImageWidth, setSelectedImageWidth] = useState<'40%' | '60%' | '80%' | '100%'>('60%');
  const [selectedImageHeight, setSelectedImageHeight] = useState<'auto' | '240px' | '320px' | '420px'>('auto');

  const parsedTags = useMemo(() => parseTagList(tagsValue), [tagsValue]);

  const updateAtSelection = (nextValue: string, start: number, end: number) => {
    const next = `${value.slice(0, start)}${nextValue}${value.slice(end)}`;
    onChange(next);
    requestAnimationFrame(() => {
      const target = textareaRef.current;
      if (!target) {
        return;
      }
      target.focus();
      const caret = start + nextValue.length;
      target.setSelectionRange(caret, caret);
    });
  };

  const surroundSelection = (prefix: string, suffix = '', fallbackText = '') => {
    const target = textareaRef.current;
    if (!target) {
      return;
    }
    const start = target.selectionStart ?? 0;
    const end = target.selectionEnd ?? 0;
    const selected = value.slice(start, end);
    updateAtSelection(`${prefix}${selected || fallbackText}${suffix}`, start, end);
  };

  const insertLinePrefix = (prefix: string, fallback = '') => {
    const target = textareaRef.current;
    if (!target) {
      return;
    }
    const start = target.selectionStart ?? 0;
    const end = target.selectionEnd ?? 0;
    const selected = value.slice(start, end);
    if (selected) {
      const selectedLines = selected
        .split('\n')
        .map(line => `${prefix}${line}`)
        .join('\n');
      updateAtSelection(selectedLines, start, end);
      return;
    }
    const lineStart = value.lastIndexOf('\n', Math.max(0, start - 1)) + 1;
    updateAtSelection(`${prefix}${fallback}`, lineStart, lineStart);
  };

  const applyHeading = (level: 1 | 2 | 3 | 4, fallback = t("editor.heading")) => {
    const target = textareaRef.current;
    if (!target) {
      return;
    }
    const start = target.selectionStart ?? 0;
    const end = target.selectionEnd ?? 0;
    const selected = value.slice(start, end);
    const prefix = `${'#'.repeat(level)} `;
    if (selected && !selected.includes('\n')) {
      updateAtSelection(`[[h${level}:${selected}]]`, start, end);
      return;
    }
    insertLinePrefix(prefix, fallback);
  };

  const insertAtCursor = (insertValue: string) => {
    const target = textareaRef.current;
    if (!target) {
      onChange(`${value}\n${insertValue}`.trimStart());
      return;
    }
    const start = target.selectionStart ?? value.length;
    const end = target.selectionEnd ?? value.length;
    updateAtSelection(insertValue, start, end);
  };

  const buildImageAttributes = (): string => {
    const attrs = [`align=${selectedImageAlign}`, `width=${selectedImageWidth}`];
    if (selectedImageHeight !== 'auto') {
      attrs.push(`height=${selectedImageHeight}`);
    }
    return attrs.join(' ');
  };

  const applyImageAttributes = () => {
    const target = textareaRef.current;
    if (!target) {
      return;
    }
    const start = target.selectionStart ?? 0;
    const lineStart = value.lastIndexOf('\n', Math.max(0, start - 1)) + 1;
    const nextLineBreak = value.indexOf('\n', start);
    const lineEnd = nextLineBreak === -1 ? value.length : nextLineBreak;
    const line = value.slice(lineStart, lineEnd);
    const imageMatch = line.match(/^\s*!\[([^\]]*)\]\(([^)]+)\)(\{[^}]+\})?\s*$/);
    if (!imageMatch) {
      return;
    }
    const updatedLine = `![${imageMatch[1]}](${imageMatch[2]}){${buildImageAttributes()}}`;
    onChange(`${value.slice(0, lineStart)}${updatedLine}${value.slice(lineEnd)}`);
  };

  const handleUploadMarkdownImage = async (event: ChangeEvent<HTMLInputElement>) => {
    if (!onUploadImage) {
      return;
    }
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) {
      return;
    }
    setUploading(true);
    try {
      const uploadedUrl = await onUploadImage(file);
      insertAtCursor(`\n![${t('editor.imageAlt')}](${uploadedUrl}){${buildImageAttributes()}}\n`);
    } finally {
      setUploading(false);
    }
  };

  const handleInsertLink = () => {
    const target = textareaRef.current;
    if (!target) {
      return;
    }
    const start = target.selectionStart ?? 0;
    const end = target.selectionEnd ?? 0;
    const selected = value.slice(start, end).trim();
    const text = window.prompt(t("editor.linkText"), selected || t("editor.link"));
    if (!text) {
      return;
    }
    const url = window.prompt(t("editor.linkUrl"), 'https://');
    if (!url) {
      return;
    }
    insertAtCursor(`[${text}](${url}){target=_blank}`);
  };

  const removeTag = (tag: string) => {
    if (!onTagsChange) {
      return;
    }
    const nextTags = parsedTags.filter(item => item !== tag);
    onTagsChange(nextTags.join(' '));
  };

  const commitTagsFromInput = (rawValue: string) => {
    if (!onTagsChange) {
      return;
    }
    const { value: normalized, hadForbiddenChar } = normalizeTagText(rawValue);
    const committed = parseTagList(normalized).join(' ');
    onTagsChange(committed);
    setTagsError(hadForbiddenChar ? t("editor.tagForbidden") : null);
  };

  const handleTagsInputChange = (rawValue: string) => {
    if (!onTagsChange) {
      return;
    }
    if (tagComposingRef.current) {
      onTagsChange(rawValue);
      return;
    }
    const { value: normalized, hadForbiddenChar } = normalizeTagText(rawValue);
    onTagsChange(normalized);
    setTagsError(hadForbiddenChar ? t("editor.tagForbidden") : null);
  };

  const handleTagsCompositionStart = () => {
    tagComposingRef.current = true;
  };

  const handleTagsCompositionEnd = (event: CompositionEvent<HTMLInputElement>) => {
    tagComposingRef.current = false;
    handleTagsInputChange(event.currentTarget.value);
  };

  const handleTagsKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
    if (event.key !== 'Enter') {
      return;
    }
    event.preventDefault();
    event.stopPropagation();
    if (tagComposingRef.current) {
      return;
    }
    commitTagsFromInput(event.currentTarget.value);
  };

  return (
    <div className={`${styles.wrapper} ${showPreview ? '' : styles.singlePane}`}>
      <section className={styles.editorPane}>
        <div className={styles.markdownHeader}>
          <span className={styles.label}>{label}</span>
          <div className={styles.markdownTools}>
            <button type="button" className={styles.markdownTextTool} onClick={() => applyHeading(1, t("editor.heading"))}>
              H1
            </button>
            <button type="button" className={styles.markdownTextTool} onClick={() => applyHeading(2, t("editor.subheading"))}>
              H2
            </button>
            <button type="button" className={styles.markdownTextTool} onClick={() => applyHeading(3, t("editor.subheading"))}>
              H3
            </button>
            <button type="button" className={styles.markdownTextTool} onClick={() => applyHeading(4, t("editor.subheading"))}>
              H4
            </button>
            <span className={styles.markdownDivider} />
            <button type="button" className={styles.markdownTextTool} onClick={() => surroundSelection('**', '**', t("editor.bold"))}>
              B
            </button>
            <button type="button" className={styles.markdownTextTool} onClick={() => surroundSelection('*', '*', t("editor.italic"))}>
              I
            </button>
            <button type="button" className={styles.markdownTextTool} onClick={() => insertLinePrefix('- ', t("editor.item"))}>
              •
            </button>
            <span className={styles.markdownDivider} />
            <button type="button" className={styles.markdownTextTool} onClick={() => insertLinePrefix('> ', t("editor.quote"))}>
              ❞
            </button>
            <button type="button" className={styles.markdownTextTool} onClick={handleInsertLink}>
              🔗
            </button>
            <select
              className={styles.markdownSelect}
              value={selectedImageAlign}
              onChange={event => setSelectedImageAlign(event.target.value as 'left' | 'center' | 'right')}
              aria-label={t("editor.imageAlign")}
              title={t("editor.imageAlign")}
            >
              <option value="left">{t("editor.left")}</option>
              <option value="center">{t("editor.center")}</option>
              <option value="right">{t("editor.right")}</option>
            </select>
            <select
              className={styles.markdownSelect}
              value={selectedImageWidth}
              onChange={event => setSelectedImageWidth(event.target.value as '40%' | '60%' | '80%' | '100%')}
              aria-label={t("editor.imageWidth")}
              title={t("editor.imageWidth")}
            >
              <option value="40%">40%</option>
              <option value="60%">60%</option>
              <option value="80%">80%</option>
              <option value="100%">100%</option>
            </select>
            <select
              className={styles.markdownSelect}
              value={selectedImageHeight}
              onChange={event => setSelectedImageHeight(event.target.value as 'auto' | '240px' | '320px' | '420px')}
              aria-label={t("editor.imageHeight")}
              title={t("editor.imageHeight")}
            >
              <option value="auto">{t("editor.heightAuto")}</option>
              <option value="240px">240px</option>
              <option value="320px">320px</option>
              <option value="420px">420px</option>
            </select>
            <button type="button" className={styles.markdownTextTool} title={t("editor.applySize")} onClick={applyImageAttributes}>
              {t("editor.apply")}
            </button>
            {onUploadImage ? (
              <>
                <input
                  ref={imageInputRef}
                  className={styles.hiddenFileInput}
                  type="file"
                  accept="image/*"
                  onChange={handleUploadMarkdownImage}
                />
                <button
                  type="button"
                  className={styles.markdownImageButton}
                  onClick={() => imageInputRef.current?.click()}
                  disabled={uploading}
                  title={t("editor.insertImage")}
                  aria-label={t("editor.insertImage")}
                >
                  <svg viewBox="0 0 24 24" aria-hidden="true">
                    <path d="M3 5.5A2.5 2.5 0 0 1 5.5 3h13A2.5 2.5 0 0 1 21 5.5v13a2.5 2.5 0 0 1-2.5 2.5h-13A2.5 2.5 0 0 1 3 18.5v-13Zm2 0v10.86l4.12-4.12a1.5 1.5 0 0 1 2.12 0l1.76 1.76 2.38-2.38a1.5 1.5 0 0 1 2.12 0L19 13.12V5.5a.5.5 0 0 0-.5-.5h-13a.5.5 0 0 0-.5.5Zm14 12.58-2.56-2.56L14 18h4.5a.5.5 0 0 0 .5-.42ZM9 8.75a1.75 1.75 0 1 1 3.5 0 1.75 1.75 0 0 1-3.5 0Z" />
                  </svg>
                </button>
              </>
            ) : null}
          </div>
        </div>
        <textarea
          ref={textareaRef}
          className={styles.textarea}
          style={{ minHeight }}
          value={value}
          onChange={event => onChange(event.target.value)}
          placeholder={placeholder}
        />
        {onTagsChange ? (
          <label className={styles.tagField}>
            <input
              className={styles.editorTagInput}
              placeholder={tagsPlaceholderText}
              value={tagsValue ?? ''}
              onChange={event => handleTagsInputChange(event.target.value)}
              onCompositionStart={handleTagsCompositionStart}
              onCompositionEnd={handleTagsCompositionEnd}
              onKeyDown={handleTagsKeyDown}
              onBlur={event => commitTagsFromInput(event.currentTarget.value)}
              enterKeyHint="done"
              autoComplete="off"
            />
            {tagsError ? <p className={styles.tagError}>{tagsError}</p> : null}
            <p className={styles.tagHint}>
              {t('editor.tagHint')}
            </p>
            <div className={styles.tagRow}>
              {parsedTags.map(tag => (
                <button
                  key={tag}
                  type="button"
                  className={styles.tagChip}
                  onClick={() => removeTag(tag)}
                  title={t("editor.tagRemoveHint")}
                >
                  #{formatTagLabel(tag)}
                </button>
              ))}
            </div>
          </label>
        ) : null}
      </section>

      {showPreview ? (
        <section className={styles.previewPane}>
          <header className={styles.paneHeader}>
            <h3 className={styles.title}>{t("editor.preview")}</h3>
          </header>
          <div
            className={styles.previewBody}
            style={{ minHeight }}
            dangerouslySetInnerHTML={{
              __html: previewHtml || `<p class="${styles.empty}">${t('editor.emptyPreview')}</p>`,
            }}
          />
        </section>
      ) : null}
    </div>
  );
}

export default MarkdownEditorField;
