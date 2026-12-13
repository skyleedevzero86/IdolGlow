import { ApiError, apiRequest } from './apiClient';

export type ArchiveGroupCode = 'news' | 'travel' | 'glow' | 'guide';

export type ArchiveSubMenuCode =
  | 'mustEat'
  | 'travelExperience'
  | 'travelLodging'
  | 'travelTransport'
  | 'schoolExperience'
  | 'academy'
  | 'glowRecommendedCourse'
  | 'seoulMetro'
  | 'kFood'
  | 'stay'
  | 'transport'
  | 'exchange'
  | 'visa'
  | 'hotAreas'
  | 'foodDelivery'
  | 'culture'
  | 'taxRefund'
  | 'entryExit';

export const ARCHIVE_GROUP_CODES: readonly ArchiveGroupCode[] = ['news', 'travel', 'glow', 'guide'];

export const ARCHIVE_SUB_MENUS: Readonly<Record<ArchiveGroupCode, readonly ArchiveSubMenuCode[]>> = {
  news: [],
  guide: [
    'seoulMetro',
    'kFood',
    'stay',
    'transport',
    'exchange',
    'visa',
    'hotAreas',
    'foodDelivery',
    'culture',
    'taxRefund',
    'entryExit',
  ],
  travel: ['mustEat', 'travelExperience', 'travelLodging', 'travelTransport'],
  glow: ['schoolExperience', 'academy', 'glowRecommendedCourse'],
};

export const ARCHIVE_COURSE_SUB_MENU: ArchiveSubMenuCode = 'glowRecommendedCourse';

export interface ArchiveClassification {
  readonly articleId: number;
  readonly group: ArchiveGroupCode | null;
  readonly subMenu: ArchiveSubMenuCode | null;
  readonly membersOnly: boolean;
  readonly version: number;
}

export interface ArchiveClassificationInput {
  readonly group: ArchiveGroupCode;
  readonly subMenu: ArchiveSubMenuCode | null;
  readonly membersOnly: boolean;
}

export interface ArchiveCourseFaq {
  readonly question: string;
  readonly answer: string;
}

export interface ArchiveCourseInput {
  readonly fee: number | null;
  readonly capacity: string;
  readonly classTime: string;
  readonly place: string;
  readonly supplies: string;
  readonly intro: string;
  readonly weeks: readonly string[];
  readonly cautions: readonly string[];
  readonly tips: readonly string[];
  readonly faqs: readonly ArchiveCourseFaq[];
}

export interface ArchiveCourse extends ArchiveCourseInput {
  readonly articleId: number;
  readonly fee: number;
}

const archivePath = (issueSlug: string, articleSlug: string): string =>
  `/admin/issues/${encodeURIComponent(issueSlug)}/articles/${encodeURIComponent(articleSlug)}/archive`;

export function fetchArchiveClassification(
  accessToken: string,
  issueSlug: string,
  articleSlug: string
): Promise<ArchiveClassification> {
  return apiRequest<ArchiveClassification>(archivePath(issueSlug, articleSlug), { accessToken });
}

export function saveArchiveClassification(
  accessToken: string,
  issueSlug: string,
  articleSlug: string,
  input: ArchiveClassificationInput
): Promise<ArchiveClassification> {
  return apiRequest<ArchiveClassification>(archivePath(issueSlug, articleSlug), {
    method: 'PUT',
    accessToken,
    json: input,
  });
}

export function removeArchiveClassification(
  accessToken: string,
  issueSlug: string,
  articleSlug: string
): Promise<void> {
  return apiRequest<void>(archivePath(issueSlug, articleSlug), { method: 'DELETE', accessToken });
}

export async function fetchArchiveCourse(
  accessToken: string,
  issueSlug: string,
  articleSlug: string
): Promise<ArchiveCourse | null> {
  try {
    return await apiRequest<ArchiveCourse>(`${archivePath(issueSlug, articleSlug)}/course`, {
      accessToken,
    });
  } catch (error) {
    if (error instanceof ApiError && error.errorCode === 'ARCHIVE_COURSE_NOT_FOUND') {
      return null;
    }
    throw error;
  }
}

export function removeArchiveCourse(
  accessToken: string,
  issueSlug: string,
  articleSlug: string
): Promise<void> {
  return apiRequest<void>(`${archivePath(issueSlug, articleSlug)}/course`, {
    method: 'DELETE',
    accessToken,
  });
}

export function saveArchiveCourse(
  accessToken: string,
  issueSlug: string,
  articleSlug: string,
  input: ArchiveCourseInput
): Promise<ArchiveCourse> {
  return apiRequest<ArchiveCourse>(`${archivePath(issueSlug, articleSlug)}/course`, {
    method: 'PUT',
    accessToken,
    json: input,
  });
}

export type ArchiveApplyResult = 'APPLIED' | 'DUPLICATE' | 'STALE' | 'IGNORED';

export interface ArchiveDeadLetter {
  readonly id: number;
  readonly consumerName: string;
  readonly eventId: string;
  readonly errorType: string | null;
  readonly failedAt: string;
  readonly reprocessedAt: string | null;
}

export interface ArchiveDeadLetterReprocessed {
  readonly deadLetter: ArchiveDeadLetter;
  readonly result: ArchiveApplyResult;
}

const ARCHIVE_DEAD_LETTER_BASE = '/admin/archive/dead-letters';

export function fetchArchiveDeadLetters(
  accessToken: string | null,
  pendingOnly: boolean
): Promise<ArchiveDeadLetter[]> {
  return apiRequest<ArchiveDeadLetter[]>(ARCHIVE_DEAD_LETTER_BASE, {
    accessToken,
    query: { pendingOnly: String(pendingOnly) },
  });
}

export function reprocessArchiveDeadLetter(
  accessToken: string | null,
  id: number
): Promise<ArchiveDeadLetterReprocessed> {
  return apiRequest<ArchiveDeadLetterReprocessed>(`${ARCHIVE_DEAD_LETTER_BASE}/${id}/reprocess`, {
    method: 'POST',
    accessToken,
  });
}
