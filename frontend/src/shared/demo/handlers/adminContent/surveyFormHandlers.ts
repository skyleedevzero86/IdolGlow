import { demoIso } from "../../demoClock";
import {
  type DemoRequest,
  type DemoRoute,
  demoXlsx,
  demoJson,
  demoNotFound,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import { nextDemoId, readDemoState, writeDemoState } from "../../demoStore";
import { submissionsFor } from "../../demoSurveySubmissions";
import {
  MEMBER_SURVEY_FORM_ID,
  MEMBER_SURVEY_TITLE_KO,
  memberSurveyKoQuestions,
} from "../member/surveyRoutes";
import {
  STATE_PREFIX,
  adminOnly,
  containsKeyword,
  oneBasedPage,
  stringField,
  stringList,
} from "./adminContentCommon";

type QuestionType =
  | "SHORT_TEXT"
  | "LONG_TEXT"
  | "SINGLE_CHOICE"
  | "MULTIPLE_CHOICE"
  | "TEXT";
type Signal = "CONCEPT" | "IDOL" | "PLACE" | "TAG";
type Status = "PLANNED" | "SCHEDULED" | "IN_PROGRESS" | "COMPLETED";

type Question = {
  readonly id: number;
  readonly order: number;
  readonly title: string;
  readonly description: string | null;
  readonly type: QuestionType;
  readonly required: boolean;
  readonly options: readonly string[];
  readonly recommendationSignal: Signal | null;
};

type SurveyForm = {
  readonly id: number;
  readonly title: string;
  readonly description: string | null;
  readonly descriptionTags: readonly string[];
  readonly status: Status;
  readonly statusLabel: string;
  readonly primaryCategory: string;
  readonly primaryCategoryLabel: string;
  readonly secondaryCategory: string | null;
  readonly secondaryCategoryLabel: string | null;
  readonly createdAt: string | null;
  readonly updatedAt: string | null;
  readonly questions: readonly Question[];
};

const FORMS = `${STATE_PREFIX}survey-forms`;

const STATUS_LABELS: Readonly<Record<Status, string>> = {
  PLANNED: "기획",
  SCHEDULED: "예정",
  IN_PROGRESS: "진행 중",
  COMPLETED: "완료",
};

const PRIMARY_LABELS: Readonly<Record<string, string>> = {
  ALL: "전체",
  TOUR_EXPERIENCE: "투어·체험",
  TRAVEL_ESSENTIALS: "여행 필수",
  BEAUTY: "뷰티",
  MEDICAL: "의료",
  ETC: "기타",
};

const SECONDARY_LABELS: Readonly<Record<string, string>> = {
  ACTIVITY: "액티비티",
  FOOD: "음식",
  K_POP: "K-POP",
  ATTRACTIONS_TICKETS: "관광지·입장권",
  PHOTO: "사진",
  TOUR: "투어",
  WIFI_SIM: "와이파이·유심",
  TRANSPORTATION: "교통",
  TRAVEL_SERVICE: "여행 서비스",
  EXCHANGE: "환전",
  INSURANCE: "보험",
  HAIR_SALON: "헤어살롱",
  K_BEAUTY: "K-뷰티",
  SKIN_CARE: "스킨케어",
  CLINIC: "클리닉",
  PHARMACY: "약국",
  VISION_CORRECTION: "시력 교정",
  HEALTH_CHECKUP: "건강검진",
  KOREAN_MEDICINE: "한방",
  SPA_HEALING: "스파·힐링",
  COUPON: "쿠폰",
};

const QUESTION_TYPES: readonly QuestionType[] = [
  "SHORT_TEXT",
  "LONG_TEXT",
  "SINGLE_CHOICE",
  "MULTIPLE_CHOICE",
  "TEXT",
];
const SIGNALS: readonly Signal[] = ["CONCEPT", "IDOL", "PLACE", "TAG"];
const STATUSES: readonly Status[] = [
  "PLANNED",
  "SCHEDULED",
  "IN_PROGRESS",
  "COMPLETED",
];

const question = (
  id: number,
  order: number,
  title: string,
  type: QuestionType,
  options: readonly string[],
  recommendationSignal: Signal | null,
): Question => ({
  id,
  order,
  title,
  description: null,
  type,
  required: order <= 2,
  options,
  recommendationSignal,
});

const form = (
  id: number,
  title: string,
  status: Status,
  primaryCategory: string,
  secondaryCategory: string | null,
  questions: readonly Question[],
): SurveyForm => ({
  id,
  title,
  description: "더 잘 맞는 체험을 추천해 드리기 위한 설문입니다.",
  descriptionTags: ["설문", PRIMARY_LABELS[primaryCategory] ?? primaryCategory],
  status,
  statusLabel: STATUS_LABELS[status],
  primaryCategory,
  primaryCategoryLabel: PRIMARY_LABELS[primaryCategory] ?? primaryCategory,
  secondaryCategory,
  secondaryCategoryLabel: secondaryCategory
    ? (SECONDARY_LABELS[secondaryCategory] ?? secondaryCategory)
    : null,
  createdAt: demoIso(-30 + id),
  updatedAt: demoIso(-5 + (id % 4)),
  questions,
});

const seed = (): SurveyForm[] => [
  form(
    MEMBER_SURVEY_FORM_ID,
    MEMBER_SURVEY_TITLE_KO(),
    "IN_PROGRESS",
    "TOUR_EXPERIENCE",
    "K_POP",
    memberSurveyKoQuestions().map((item) => ({
      id: item.id,
      order: item.order,
      title: item.title,
      description: null,
      type: item.type,
      required: item.required,
      options: item.options,
      recommendationSignal: item.signal,
    })),
  ),
  form(2, "뷰티 체험 만족도 조사", "COMPLETED", "BEAUTY", "K_BEAUTY", [
    question(
      21,
      1,
      "체험 만족도는?",
      "SINGLE_CHOICE",
      ["매우 만족", "만족", "보통", "불만족"],
      null,
    ),
    question(
      22,
      2,
      "다시 받고 싶은 체험은?",
      "MULTIPLE_CHOICE",
      ["메이크업", "퍼스널 컬러", "스킨케어"],
      "TAG",
    ),
  ]),
  form(
    3,
    "연말 공연 수요 조사",
    "SCHEDULED",
    "TOUR_EXPERIENCE",
    "ATTRACTIONS_TICKETS",
    [
      question(
        31,
        1,
        "보고 싶은 공연 장르는?",
        "SINGLE_CHOICE",
        ["콘서트", "뮤지컬", "페스티벌"],
        "TAG",
      ),
    ],
  ),
  form(4, "여행 준비물 설문", "PLANNED", "TRAVEL_ESSENTIALS", "WIFI_SIM", [
    question(
      41,
      1,
      "필요한 서비스를 골라 주세요",
      "MULTIPLE_CHOICE",
      ["유심", "환전", "교통카드"],
      "TAG",
    ),
  ]),
];

const read = (): SurveyForm[] => readDemoState(FORMS, seed);
const save = (rows: SurveyForm[]): void => writeDemoState(FORMS, rows);
const find = (id: number): SurveyForm | null =>
  read().find((item) => item.id === id) ?? null;

const isChoice = (type: QuestionType): boolean =>
  type === "SINGLE_CHOICE" || type === "MULTIPLE_CHOICE";

const summaryOf = (item: SurveyForm) => {
  const { questions, ...rest } = item;
  return {
    ...rest,
    active: item.status === "IN_PROGRESS",
    questionCount: questions.length,
    requiredQuestionCount: questions.filter((entry) => entry.required).length,
    choiceQuestionCount: questions.filter((entry) => isChoice(entry.type))
      .length,
  };
};

const matches = (request: DemoRequest, item: SurveyForm): boolean => {
  const status = request.query.get("status");
  const primary = request.query.get("primaryCategory");
  const secondary = request.query.get("secondaryCategory");
  return (
    containsKeyword(request.query.get("keyword"), [
      item.title,
      item.description,
    ]) &&
    (!status || item.status === status) &&
    (!primary || item.primaryCategory === primary) &&
    (!secondary || item.secondaryCategory === secondary)
  );
};

const pageList = (request: DemoRequest): Response => {
  const rows = read()
    .filter((item) => matches(request, item))
    .map(summaryOf);
  const { items, ...meta } = oneBasedPage(
    rows,
    queryNumber(request, "page", 1),
    queryNumber(request, "size", 10),
  );
  return demoJson({ content: items, ...meta });
};

const questionsFromBody = (value: unknown, formId: number): Question[] =>
  (Array.isArray(value) ? value : []).map((raw: unknown, index: number) => {
    const entry =
      raw && typeof raw === "object" ? (raw as Record<string, unknown>) : {};
    return {
      id: formId * 100 + index + 1,
      order: typeof entry.order === "number" ? entry.order : index + 1,
      title: stringField(entry.title, ""),
      description: stringField(entry.description, "") || null,
      type: QUESTION_TYPES.find((type) => type === entry.type) ?? "SHORT_TEXT",
      required: entry.required === true,
      options: stringList(entry.options),
      recommendationSignal:
        SIGNALS.find((signal) => signal === entry.recommendationSignal) ?? null,
    };
  });

const fromBody = (
  request: DemoRequest,
  previous: SurveyForm | null,
): SurveyForm => {
  const body = readJsonBody<Record<string, unknown>>(request);
  const id = previous?.id ?? nextDemoId(FORMS, 100);
  const status =
    STATUSES.find((value) => value === body.status) ??
    previous?.status ??
    "PLANNED";
  const primary = stringField(
    body.primaryCategory,
    previous?.primaryCategory ?? "ALL",
  );
  const secondary =
    typeof body.secondaryCategory === "string" ? body.secondaryCategory : null;
  return {
    id,
    title: stringField(body.title, previous?.title ?? ""),
    description: typeof body.description === "string" ? body.description : null,
    descriptionTags: stringList(body.descriptionTags),
    status,
    statusLabel: STATUS_LABELS[status],
    primaryCategory: primary,
    primaryCategoryLabel: PRIMARY_LABELS[primary] ?? primary,
    secondaryCategory: secondary,
    secondaryCategoryLabel: secondary
      ? (SECONDARY_LABELS[secondary] ?? secondary)
      : null,
    createdAt: previous?.createdAt ?? new Date().toISOString(),
    updatedAt: new Date().toISOString(),
    questions: questionsFromBody(body.questions, id),
  };
};

const upsert = (
  request: DemoRequest,
  previous: SurveyForm | null,
): Response => {
  const next = fromBody(request, previous);
  save(
    previous
      ? read().map((item) => (item.id === previous.id ? next : item))
      : [next, ...read()],
  );
  return demoJson(next, previous ? 200 : 201);
};

const current = (): SurveyForm | null =>
  read().find((item) => item.status === "IN_PROGRESS") ?? null;

const percentOf = (count: number, total: number): number =>
  Math.round((count / Math.max(1, total)) * 1000) / 10;

const statisticsOf = (item: SurveyForm) => {
  const submissions = submissionsFor(item);
  return {
    formId: item.id,
    title: item.title,
    participantCount: submissions.length,
    questions: item.questions.map((entry) => {
      const written = !isChoice(entry.type);
      const answers = submissions
        .map((submission) => submission.answers.find((answer) => answer.questionId === entry.id))
        .filter((answer) => answer && (answer.selectedOptions.length > 0 || !!answer.answerText?.trim()));
      return {
        questionId: entry.id,
        order: entry.order,
        title: entry.title,
        required: entry.required,
        written,
        responseCount: answers.length,
        options: written
          ? []
          : entry.options.map((label) => {
              const count = answers.filter((answer) => answer?.selectedOptions.includes(label)).length;
              return { label, count, percent: percentOf(count, answers.length) };
            }),
      };
    }),
  };
};

const PARTICIPANT_MAX_SIZE = 50;

const participantsOf = (item: SurveyForm, request: DemoRequest) => {
  const rows = submissionsFor(item);
  const size = Math.min(Math.max(queryNumber(request, "size", 20), 1), PARTICIPANT_MAX_SIZE);
  const page = Math.max(queryNumber(request, "page", 0), 0);
  const totalPages = Math.max(1, Math.ceil(rows.length / size));
  return {
    items: rows.slice(page * size, page * size + size).map((row) => ({
      submissionId: row.id,
      userId: row.userId,
      name: row.name,
      accessLabel: row.accessLabel,
      loginId: row.loginId,
      submittedAt: row.submittedAt,
    })),
    page,
    size,
    totalElements: rows.length,
    totalPages,
    hasNext: (page + 1) * size < rows.length,
  };
};

const statisticsFile = (item: SurveyForm): Response => {
  const statistics = statisticsOf(item);
  const rows: (readonly unknown[])[] = [
    ["문항", "선택지", "응답 수", "비율(%)"],
  ];
  for (const entry of statistics.questions) {
    if (entry.written)
      rows.push([entry.title, "(주관식)", entry.responseCount, ""]);
    for (const option of entry.options)
      rows.push([entry.title, option.label, option.count, option.percent]);
  }
  return demoXlsx(rows, `survey-${item.id}-statistics.xlsx`);
};

const withForm = (
  handle: (item: SurveyForm, request: DemoRequest) => Response,
) =>
  adminOnly((request: DemoRequest) => {
    const item = find(Number(request.params.id));
    return item ? handle(item, request) : demoNotFound();
  });

export const surveyFormRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/admin/survey-forms/current",
    handle: adminOnly(() => {
      const item = current();
      return item ? demoJson(item) : new Response(null, { status: 204 });
    }),
  },
  {
    method: "PUT",
    path: "/admin/survey-forms/current",
    handle: adminOnly((request) => upsert(request, current())),
  },
  {
    method: "GET",
    path: "/admin/survey-forms/page",
    handle: adminOnly(pageList),
  },
  {
    method: "GET",
    path: "/admin/survey-forms",
    handle: adminOnly((request) =>
      demoJson(
        read()
          .filter((item) => matches(request, item))
          .map(summaryOf),
      ),
    ),
  },
  {
    method: "POST",
    path: "/admin/survey-forms",
    handle: adminOnly((request) => upsert(request, null)),
  },
  {
    method: "GET",
    path: "/admin/survey-forms/:id/statistics",
    handle: withForm((item) => demoJson(statisticsOf(item))),
  },
  {
    method: "GET",
    path: "/admin/survey-forms/:id/participants",
    handle: withForm((item, request) => demoJson(participantsOf(item, request))),
  },
  {
    method: "GET",
    path: "/admin/survey-forms/:id/statistics.xlsx",
    handle: withForm(statisticsFile),
  },
  {
    method: "GET",
    path: "/admin/survey-forms/:id",
    handle: withForm((item) => demoJson(item)),
  },
  {
    method: "PUT",
    path: "/admin/survey-forms/:id",
    handle: withForm((item, request) => upsert(request, item)),
  },
];
