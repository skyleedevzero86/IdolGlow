const SESSION_KEY = "idolglow-demo-survey-submissions";
const DAY_MS = 24 * 60 * 60 * 1000;
const SEED_NAMES = [
  "민지",
  "하린",
  "지우",
  "서윤",
  "도윤",
  "예린",
  "시우",
  "하준",
  "유나",
  "태오",
] as const;
const SEED_ACCESS = [
  "카카오로그인",
  "네이버로그인",
  "구글로그인",
  "웹로그인",
] as const;
const SEED_TEXTS = [
  "친구와 둘이 가고 싶어요",
  "사진 많이 남기고 싶어요",
  "IVE",
  "SEVENTEEN",
  "조용한 곳이 좋아요",
] as const;

export type DemoSurveyAnswer = {
  readonly questionId: number;
  readonly answerText: string | null;
  readonly selectedOptions: readonly string[];
};

export type DemoSurveySubmission = {
  readonly id: number;
  readonly formId: number;
  readonly userId: number;
  readonly name: string;
  readonly accessLabel: string;
  readonly loginId: string;
  readonly submittedAt: string;
  readonly answers: readonly DemoSurveyAnswer[];
};

export type DemoSurveyQuestionShape = {
  readonly id: number;
  readonly type: string;
  readonly options: readonly string[];
};

export type DemoSurveyFormShape = {
  readonly id: number;
  readonly questions: readonly DemoSurveyQuestionShape[];
};

const isChoice = (type: string): boolean =>
  type === "SINGLE_CHOICE" || type === "MULTIPLE_CHOICE";

function readSession(): DemoSurveySubmission[] {
  try {
    const raw = window.sessionStorage.getItem(SESSION_KEY);
    return raw ? (JSON.parse(raw) as DemoSurveySubmission[]) : [];
  } catch (error) {
    console.warn("세션 저장소의 설문 응답을 읽지 못했습니다", error);
    return [];
  }
}

export function addSessionSubmission(
  submission: Omit<DemoSurveySubmission, "id">,
): DemoSurveySubmission {
  const rows = readSession();
  const saved: DemoSurveySubmission = {
    ...submission,
    id: 9000 + rows.length + 1,
  };
  try {
    window.sessionStorage.setItem(
      SESSION_KEY,
      JSON.stringify([...rows, saved]),
    );
  } catch (error) {
    console.warn("세션 저장소에 설문 응답을 저장하지 못했습니다", error);
  }
  return saved;
}

export function latestSessionSubmission(
  userId: number,
  formId: number,
): DemoSurveySubmission | null {
  const rows = readSession().filter(
    (row) => row.userId === userId && row.formId === formId,
  );
  return rows[rows.length - 1] ?? null;
}

function seedAnswer(
  question: DemoSurveyQuestionShape,
  index: number,
): DemoSurveyAnswer {
  if (!isChoice(question.type)) {
    return {
      questionId: question.id,
      answerText: SEED_TEXTS[(index + question.id) % SEED_TEXTS.length],
      selectedOptions: [],
    };
  }
  const count = Math.max(question.options.length, 1);
  const first = question.options[(index + question.id) % count];
  const second = question.options[(index * 3 + question.id + 1) % count];
  const selected =
    question.type === "MULTIPLE_CHOICE" && index % 2 === 0 && second !== first
      ? [first, second]
      : [first];
  return {
    questionId: question.id,
    answerText: null,
    selectedOptions: selected.filter(Boolean),
  };
}

function seededSubmissions(form: DemoSurveyFormShape): DemoSurveySubmission[] {
  const size = 5 + (form.id % 4) * 2;
  return Array.from({ length: size }, (_, index) => ({
    id: form.id * 100 + index + 1,
    formId: form.id,
    userId: 500 + index,
    name: SEED_NAMES[index % SEED_NAMES.length],
    accessLabel: SEED_ACCESS[index % SEED_ACCESS.length],
    loginId: `fan${index + 1}@example.com`,
    submittedAt: new Date(Date.now() - (size - index) * DAY_MS).toISOString(),
    answers: form.questions.map((question) => seedAnswer(question, index)),
  }));
}

export function submissionsFor(
  form: DemoSurveyFormShape,
): DemoSurveySubmission[] {
  const session = readSession().filter((row) => row.formId === form.id);
  return [...seededSubmissions(form), ...session].sort((a, b) =>
    b.submittedAt.localeCompare(a.submittedAt),
  );
}
