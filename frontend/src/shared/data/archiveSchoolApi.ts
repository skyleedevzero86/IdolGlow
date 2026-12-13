import { apiRequest } from "./apiClient";
import type {
  ArchiveSchool,
  SchoolBenefit,
  SchoolClassTime,
  SchoolCourse,
  SchoolFeature,
  SchoolPerk,
  SchoolRegion,
  SchoolSeason,
  SchoolTerm,
} from "./archiveSchools";

export interface ArchiveSchoolInput {
  readonly name: string;
  readonly region: SchoolRegion;
  readonly course: SchoolCourse;
  readonly classTime: SchoolClassTime;
  readonly tuition: number | null;
  readonly applicationFee: number | null;
  readonly applyStartsAt: string | null;
  readonly applyEndsAt: string | null;
  readonly terms: readonly ArchiveSchoolTermInput[];
  readonly perks: readonly SchoolPerk[];
  readonly features: readonly SchoolFeature[];
  readonly benefits: readonly SchoolBenefit[];
  readonly imageUrls: readonly string[];
  readonly partner: boolean;
  readonly intro: string;
  readonly curriculum: string;
  readonly strengths: string;
  readonly cautions: string;
}

export interface ArchiveSchoolTermInput {
  readonly year: number | null;
  readonly season: SchoolSeason;
  readonly startsAt: string | null;
  readonly endsAt: string | null;
}

export interface ServerArchiveSchool {
  readonly id: number;
  readonly name: string;
  readonly region: SchoolRegion;
  readonly course: SchoolCourse;
  readonly classTime: SchoolClassTime;
  readonly tuition: number;
  readonly applicationFee: number;
  readonly applyStartsAt: string;
  readonly applyEndsAt: string;
  readonly status: string;
  readonly terms: readonly SchoolTerm[];
  readonly perks: readonly SchoolPerk[];
  readonly features: readonly SchoolFeature[];
  readonly benefits: readonly SchoolBenefit[];
  readonly imageUrls: readonly string[];
  readonly partner: boolean;
  readonly intro: string;
  readonly curriculum: string;
  readonly strengths: string;
  readonly cautions: string;
  readonly version: number;
}

interface ArchiveSchoolPage {
  readonly items: readonly ServerArchiveSchool[];
  readonly totalCount: number;
}

const PUBLIC_PATH = "/api/idolglow/archive/schools";
const ADMIN_PATH = "/admin/archive/schools";
const LIST_QUERY = "?page=1&size=50";
export const SERVER_ID_PREFIX = "s";

const linesOf = (text: string): readonly string[] =>
  text.split("\n").filter((line) => line.trim());

const toArchiveSchool = (school: ServerArchiveSchool): ArchiveSchool => ({
  id: `${SERVER_ID_PREFIX}${school.id}`,
  name: school.name,
  region: school.region,
  course: school.course,
  applyStartsAt: school.applyStartsAt,
  applyEndsAt: school.applyEndsAt,
  rating: 0,
  reviewCount: 0,
  applicantCount: 0,
  tuition: school.tuition,
  applicationFee: school.applicationFee,
  memberTuition: school.tuition,
  memberApplicationFee: school.applicationFee,
  terms: school.terms,
  perks: school.perks,
  features: school.features,
  benefits: school.benefits,
  classTime: school.classTime,
  partner: school.partner,
  imageUrls: school.imageUrls,
  sections: {
    intro: linesOf(school.intro),
    curriculum: linesOf(school.curriculum),
    strengths: linesOf(school.strengths),
    cautions: linesOf(school.cautions),
  },
});

export async function fetchArchiveSchools(): Promise<readonly ArchiveSchool[]> {
  const page = await apiRequest<ArchiveSchoolPage>(`${PUBLIC_PATH}${LIST_QUERY}`);
  return page.items.map(toArchiveSchool);
}

export async function fetchAdminArchiveSchools(
  accessToken: string,
): Promise<readonly ServerArchiveSchool[]> {
  const page = await apiRequest<ArchiveSchoolPage>(`${ADMIN_PATH}${LIST_QUERY}`, {
    accessToken,
  });
  return page.items;
}

export function createArchiveSchool(
  accessToken: string,
  input: ArchiveSchoolInput,
): Promise<ServerArchiveSchool> {
  return apiRequest<ServerArchiveSchool>(ADMIN_PATH, {
    method: "POST",
    accessToken,
    json: input,
  });
}

export function updateArchiveSchool(
  accessToken: string,
  schoolId: number,
  input: ArchiveSchoolInput,
): Promise<ServerArchiveSchool> {
  return apiRequest<ServerArchiveSchool>(`${ADMIN_PATH}/${schoolId}`, {
    method: "PUT",
    accessToken,
    json: input,
  });
}

export function deleteArchiveSchool(
  accessToken: string,
  schoolId: number,
): Promise<void> {
  return apiRequest<void>(`${ADMIN_PATH}/${schoolId}`, {
    method: "DELETE",
    accessToken,
  });
}
