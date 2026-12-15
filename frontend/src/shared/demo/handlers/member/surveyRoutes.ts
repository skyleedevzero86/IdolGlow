import type { DemoAccount } from "../../demoAccounts";
import { type DemoLocalizedText, DEMO_PRODUCTS } from "../../demoCatalog";
import {
  type DemoLang,
  type DemoRequest,
  type DemoRoute,
  demoJson,
  demoNoContent,
  queryNumber,
  readJsonBody,
} from "../../demoHttp";
import {
  nextDemoId,
  readDemoState,
  updateDemoState,
  writeDemoState,
} from "../../demoStore";
import { demoDate } from "../../demoClock";
import {
  addSessionSubmission,
  latestSessionSubmission,
  submissionsFor,
} from "../../demoSurveySubmissions";
import { demoTourAttractions } from "./catalogRoutes";
import { localized, recommendationItem, withAccount } from "./memberSupport";

type QuestionSeed = {
  readonly id: number;
  readonly title: DemoLocalizedText;
  readonly type: "SHORT_TEXT" | "SINGLE_CHOICE" | "MULTIPLE_CHOICE";
  readonly required: boolean;
  readonly options: readonly DemoLocalizedText[];
  readonly signal: "CONCEPT" | "IDOL" | "PLACE" | "TAG" | null;
};

type StoredSubmission = {
  readonly id: number;
  readonly formId: number;
  readonly submittedAt: string;
  readonly answers: readonly {
    readonly questionId: number;
    readonly answerText: string | null;
    readonly selectedOptions: readonly string[];
  }[];
};

type StoredUserSurvey = {
  readonly id: number;
  readonly concept: string;
  readonly idolName: string;
  readonly visitStartDate: string;
  readonly visitEndDate: string;
  readonly visitStartTime?: string | null;
  readonly visitEndTime?: string | null;
  readonly places: readonly string[];
};

type MailSetting = {
  readonly active: boolean;
  readonly preferredBasis: "AUTO" | "POPULAR";
  readonly consentSource: "MY_SURVEY" | "MYPAGE" | null;
  readonly consentedAt: string | null;
  readonly unsubscribedAt: string | null;
};

export const MEMBER_SURVEY_FORM_ID = 11;
const FORM_ID = MEMBER_SURVEY_FORM_ID;

const text = (
  ko: string,
  en: string,
  ja: string,
  zh: string,
): DemoLocalizedText => ({ ko, en, ja, zh });

const QUESTIONS: readonly QuestionSeed[] = [
  {
    id: 111,
    title: text(
      "좋아하는 무대 콘셉트는?",
      "Which stage concept do you like?",
      "好きなステージコンセプトは?",
      "你喜欢哪种舞台风格?",
    ),
    type: "SINGLE_CHOICE",
    required: true,
    options: [
      text("걸크러시", "Girl crush", "ガールクラッシュ", "女团酷飒"),
      text("청량", "Fresh", "爽やか", "清爽"),
      text("몽환", "Dreamy", "幻想的", "梦幻"),
    ],
    signal: "CONCEPT",
  },
  {
    id: 112,
    title: text(
      "최애 아이돌 이름",
      "Favorite idol",
      "推しアイドル名",
      "最喜欢的偶像",
    ),
    type: "SHORT_TEXT",
    required: false,
    options: [],
    signal: "IDOL",
  },
  {
    id: 113,
    title: text(
      "가 보고 싶은 동네",
      "Neighborhoods to visit",
      "行ってみたいエリア",
      "想去的街区",
    ),
    type: "MULTIPLE_CHOICE",
    required: true,
    options: [
      text("성수", "Seongsu", "聖水", "圣水"),
      text("홍대", "Hongdae", "弘大", "弘大"),
      text("북촌", "Bukchon", "北村", "北村"),
      text("강남", "Gangnam", "江南", "江南"),
    ],
    signal: "PLACE",
  },
  {
    id: 114,
    title: text(
      "관심 있는 체험",
      "Experiences you are interested in",
      "興味のある体験",
      "感兴趣的体验",
    ),
    type: "MULTIPLE_CHOICE",
    required: false,
    options: [
      text("댄스", "Dance", "ダンス", "舞蹈"),
      text("메이크업", "Makeup", "メイク", "妆容"),
      text("굿즈", "Goods", "グッズ", "周边"),
    ],
    signal: "TAG",
  },
];

const FORM_TEXT = {
  title: text(
    "K-컬처 여행 취향 설문",
    "K-culture Travel Taste Survey",
    "K-カルチャー旅行の好みアンケート",
    "K文化旅行偏好问卷",
  ),
  description: text(
    "몇 가지 질문에 답하면 취향에 맞는 K-컬처 체험 코스를 추천해 드립니다.",
    "Answer a few questions and we will recommend K-culture experiences that match your taste.",
    "いくつかの質問に答えると、好みに合ったK-カルチャー体験コースをおすすめします。",
    "回答几个问题，我们将为您推荐符合喜好的K文化体验路线。",
  ),
  status: text("진행 중", "In progress", "実施中", "进行中"),
  category: text(
    "투어·체험",
    "Tours & experiences",
    "ツアー・体験",
    "旅游体验",
  ),
  secondary: text("K-팝", "K-pop", "K-POP", "K-pop"),
  resultTitle: text(
    "맞춤 추천 결과",
    "Your recommendations",
    "あなたへのおすすめ",
    "专属推荐结果",
  ),
  resultSubtitle: text(
    "응답을 바탕으로 코스를 골랐어요",
    "We picked a course based on your answers",
    "回答をもとにコースを選びました",
    "根据您的回答挑选了路线",
  ),
  narrative: text(
    "선택한 지역·관심사·예산을 함께 고려해 가장 잘 맞는 체험을 순서대로 담았습니다.",
    "We ranked the experiences that best match your chosen area, interests, and budget.",
    "選んだエリア・関心・予算をもとに、最も合う体験を順に並べました。",
    "综合您选择的地区、兴趣和预算，按匹配度排列了最合适的体验。",
  ),
  reasonConcept: text(
    "선택한 콘셉트와 어울려요",
    "Matches your concept",
    "選んだコンセプトに合います",
    "符合您选择的风格",
  ),
  reasonPlace: text(
    "가고 싶은 동네와 가까워요",
    "Close to your neighborhoods",
    "行きたいエリアに近いです",
    "靠近您想去的街区",
  ),
} as const;

export function memberSurveyKoQuestions() {
  return QUESTIONS.map((question, index) => ({
    id: question.id,
    order: index + 1,
    title: question.title.ko,
    type: question.type,
    required: question.required,
    options: question.options.map((option) => option.ko),
    signal: question.signal,
  }));
}

export const MEMBER_SURVEY_TITLE_KO = (): string => FORM_TEXT.title.ko;

function koOption(questionId: number, value: string): string {
  const question = QUESTIONS.find((item) => item.id === questionId);
  const option = question?.options.find((item) => Object.values(item).includes(value));
  return option?.ko ?? value;
}

const memberFormShape = () => ({ id: FORM_ID, questions: memberSurveyKoQuestions() });

function formResponse(lang: DemoLang) {
  return {
    id: FORM_ID,
    title: localized(FORM_TEXT.title, lang),
    description: localized(FORM_TEXT.description, lang),
    descriptionTags: ["TRAVEL", "K-POP"],
    status: "IN_PROGRESS",
    statusLabel: localized(FORM_TEXT.status, lang),
    primaryCategory: "TOUR_EXPERIENCE",
    primaryCategoryLabel: localized(FORM_TEXT.category, lang),
    secondaryCategory: "K_POP",
    secondaryCategoryLabel: localized(FORM_TEXT.secondary, lang),
    createdAt: "2026-11-01T09:00:00",
    questions: QUESTIONS.map((question, index) => ({
      id: question.id,
      order: index + 1,
      title: localized(question.title, lang),
      description: null,
      type: question.type,
      required: question.required,
      options: question.options.map((option) => localized(option, lang)),
      recommendationSignal: question.signal,
    })),
  };
}

const submissionKey = (account: DemoAccount): string =>
  `member-survey-submission-${account.key}`;
const SEEDED_SUBMISSION_ACCOUNT_IDS: readonly number[] = [101, 1];

const seedSubmission =
  (account: DemoAccount) => (): StoredSubmission | null =>
    SEEDED_SUBMISSION_ACCOUNT_IDS.includes(account.id)
      ? {
          id: 60 + account.id,
          formId: FORM_ID,
          submittedAt: new Date(Date.now() - 3 * 24 * 60 * 60 * 1000).toISOString(),
          answers: [
            { questionId: 111, answerText: null, selectedOptions: ["청량"] },
            { questionId: 112, answerText: "IVE", selectedOptions: [] },
            { questionId: 113, answerText: null, selectedOptions: ["성수", "북촌"] },
          ],
        }
      : null;

const readSubmission = (account: DemoAccount): StoredSubmission | null => {
  const latest = latestSessionSubmission(account.id, FORM_ID);
  if (latest) {
    return { id: latest.id, formId: latest.formId, submittedAt: latest.submittedAt, answers: latest.answers };
  }
  return readDemoState<StoredSubmission | null>(submissionKey(account), seedSubmission(account));
};

function personalized(lang: DemoLang, size: number, fallback: boolean) {
  return DEMO_PRODUCTS.slice(0, size).map((product, index) => ({
    ...recommendationItem(product, lang),
    matchedTags: fallback ? [] : product.tags.slice(0, 1),
    reasons: fallback
      ? []
      : [
          {
            code: index % 2 === 0 ? "CONCEPT_MATCH" : "PLACE_MATCH",
            label: localized(
              index % 2 === 0 ? FORM_TEXT.reasonConcept : FORM_TEXT.reasonPlace,
              lang,
            ),
          },
        ],
    fallback: fallback ? "POPULAR" : null,
  }));
}

function recommendation(
  submission: StoredSubmission,
  lang: DemoLang,
  useLlm: boolean,
) {
  const values = (questionId: number): string[] => {
    const answer = submission.answers.find(
      (item) => item.questionId === questionId,
    );
    if (!answer) return [];
    return answer.answerText
      ? [answer.answerText]
      : [...answer.selectedOptions];
  };
  const signals = [
    { type: "CONCEPT", source: "FORM", values: values(111) },
    { type: "IDOL", source: "FORM", values: values(112) },
    { type: "PLACE", source: "FORM", values: values(113) },
    { type: "TAG", source: "FORM", values: values(114) },
  ].filter((signal) => signal.values.length > 0);
  return {
    submissionId: submission.id,
    llmEnhanced: useLlm,
    llmPending: false,
    title: localized(FORM_TEXT.resultTitle, lang),
    subtitle: localized(FORM_TEXT.resultSubtitle, lang),
    narrative: localized(FORM_TEXT.narrative, lang),
    attractions: demoTourAttractions(submission.id, 5).map(
      ({ mapX: _x, mapY: _y, score: _s, ...rest }) => rest,
    ),
    recommendedProducts: personalized(lang, 4, false),
    usedSignals: signals,
  };
}

function submitForm(request: DemoRequest, account: DemoAccount): Response {
  const body = readJsonBody<{ answers: StoredSubmission["answers"] }>(request);
  const saved = addSessionSubmission({
    formId: FORM_ID,
    userId: account.id,
    name: account.nickname,
    accessLabel: "웹로그인",
    loginId: account.email,
    submittedAt: new Date().toISOString(),
    answers: (body.answers ?? []).map((answer) => ({
      questionId: Number(answer.questionId),
      answerText: answer.answerText ?? null,
      selectedOptions: (answer.selectedOptions ?? []).map((value) => koOption(Number(answer.questionId), value)),
    })),
  });
  const submission: StoredSubmission = {
    id: saved.id,
    formId: saved.formId,
    submittedAt: saved.submittedAt,
    answers: saved.answers,
  };
  return demoJson(submission, 201);
}

const userSurveyKey = (account: DemoAccount): string =>
  `member-user-survey-${account.key}`;

const SEEDED_SURVEY_ACCOUNT_IDS: readonly number[] = [101, 1];

const seedUserSurvey =
  (account: DemoAccount) => (): StoredUserSurvey | null =>
    SEEDED_SURVEY_ACCOUNT_IDS.includes(account.id)
      ? {
          id: 10 + account.id,
          concept: "LOVELY_FRESH",
          idolName: "IVE",
          visitStartDate: demoDate(7),
          visitEndDate: demoDate(11),
          visitStartTime: null,
          visitEndTime: null,
          places: ["성수", "홍대", "북촌"],
        }
      : null;

const readUserSurvey = (account: DemoAccount): StoredUserSurvey | null =>
  readDemoState<StoredUserSurvey | null>(
    userSurveyKey(account),
    seedUserSurvey(account),
  );

const mailKey = (account: DemoAccount): string =>
  `member-reco-mail-${account.key}`;

function mailSetting(account: DemoAccount) {
  const setting = readDemoState<MailSetting>(mailKey(account), () => ({
    active: false,
    preferredBasis: "AUTO",
    consentSource: null,
    consentedAt: null,
    unsubscribedAt: null,
  }));
  const hasUserSurvey = readUserSurvey(account) !== null;
  const [local, domain] = account.email.split("@");
  return {
    ...setting,
    hasUserSurvey,
    expectedBasis:
      hasUserSurvey && setting.preferredBasis === "AUTO"
        ? "PERSONALIZED"
        : "POPULAR",
    maskedEmail: `${local.slice(0, 2)}***@${domain}`,
  };
}

const LATEST_KEY = "member-latest-in-korea";

const accountRoute = (
  method: DemoRoute["method"],
  path: string,
  handle: (request: DemoRequest, account: DemoAccount) => Response,
): DemoRoute => ({
  method,
  path,
  handle: (request) =>
    withAccount(request, (account) => handle(request, account)),
});

function submissionRecommendation(
  request: DemoRequest,
  account: DemoAccount,
): Response {
  const submissionId = Number(request.params.submissionId);
  const latest = readSubmission(account);
  const submission: StoredSubmission =
    latest && latest.id === submissionId
      ? latest
      : {
          id: submissionId,
          formId: FORM_ID,
          submittedAt: latest?.submittedAt ?? new Date().toISOString(),
          answers: latest?.answers ?? [],
        };
  return demoJson(
    recommendation(
      submission,
      request.lang,
      request.query.get("useLlm") !== "false",
    ),
  );
}

function unsubscribeMail(request: DemoRequest): Response {
  if (request.account) {
    const current = mailSetting(request.account);
    writeDemoState<MailSetting>(mailKey(request.account), {
      active: false,
      preferredBasis: current.preferredBasis,
      consentSource: current.consentSource,
      consentedAt: current.consentedAt,
      unsubscribedAt: new Date().toISOString(),
    });
  }
  return demoJson({ processed: true, message: "수신 거부를 처리했습니다." });
}

const filterByTag = (request: DemoRequest) => {
  const tag = request.query.get("tag")?.trim();
  const keyword = request.query.get("query")?.trim();
  return DEMO_PRODUCTS.filter(
    (product) =>
      (!tag || product.tags.includes(tag) || product.categoryLabel === tag) &&
      (!keyword ||
        product.name.ko.includes(keyword) ||
        product.name.en.toLowerCase().includes(keyword.toLowerCase())),
  );
};

export const surveyRoutes: readonly DemoRoute[] = [
  {
    method: "GET",
    path: "/survey-forms/current",
    handle: (request) => demoJson(formResponse(request.lang)),
  },
  {
    method: "GET",
    path: "/survey-forms/current/participants",
    handle: () => demoJson({ count: submissionsFor(memberFormShape()).length }),
  },
  accountRoute("POST", "/survey-forms/current/submissions", submitForm),
  accountRoute(
    "GET",
    "/survey-forms/current/submissions/me/latest",
    (_request, account) => {
      const submission = readSubmission(account);
      return submission ? demoJson(submission) : demoNoContent();
    },
  ),
  accountRoute(
    "POST",
    "/survey-forms/current/submissions/:submissionId/recommendation",
    submissionRecommendation,
  ),
  accountRoute(
    "GET",
    "/survey-forms/current/submissions/:submissionId/recommendation",
    submissionRecommendation,
  ),
  accountRoute(
    "GET",
    "/survey-forms/current/submissions/me/latest/recommendation",
    (request, account) => {
      const submission = readSubmission(account);
      if (!submission) return demoNoContent();
      return demoJson(
        recommendation(
          submission,
          request.lang,
          request.query.get("useLlm") === "true",
        ),
      );
    },
  ),
  accountRoute("GET", "/surveys", (_request, account) => {
    const survey = readUserSurvey(account);
    return survey ? demoJson(survey) : demoNoContent();
  }),
  accountRoute("POST", "/surveys", (request, account) => {
    const body = readJsonBody<StoredUserSurvey>(request);
    const id = nextDemoId("member-user-survey", 20);
    writeDemoState<StoredUserSurvey>(userSurveyKey(account), {
      id,
      concept: body.concept ?? "ETC",
      idolName: body.idolName ?? "",
      visitStartDate: body.visitStartDate ?? "",
      visitEndDate: body.visitEndDate ?? "",
      visitStartTime: body.visitStartTime ?? null,
      visitEndTime: body.visitEndTime ?? null,
      places: body.places ?? [],
    });
    return demoJson({ id }, 201);
  }),
  accountRoute("DELETE", "/surveys/places", (_request, account) => {
    const survey = readUserSurvey(account);
    if (survey)
      writeDemoState<StoredUserSurvey>(userSurveyKey(account), {
        ...survey,
        places: [],
      });
    return demoNoContent();
  }),
  {
    method: "GET",
    path: "/products/recommendations/latest-in-korea",
    handle: (request) => {
      const ids = readDemoState<number[]>(LATEST_KEY, () => [3, 1, 5, 8, 2]);
      const tagged = filterByTag(request).map((product) => product.id);
      return demoJson(
        ids
          .filter((id) => tagged.includes(id))
          .slice(0, queryNumber(request, "size", 20))
          .map((id) =>
            recommendationItem(
              DEMO_PRODUCTS.find((item) => item.id === id) ?? DEMO_PRODUCTS[0],
              request.lang,
            ),
          ),
      );
    },
  },
  {
    method: "GET",
    path: "/products/recommendations/admin-picked",
    handle: (request) => {
      const picked = readDemoState<number[]>("member-admin-picked", () => [
        1, 2, 4, 6, 7,
      ]);
      return demoJson(
        filterByTag(request)
          .filter((product) => picked.includes(product.id))
          .slice(0, queryNumber(request, "size", 20))
          .map((product) => recommendationItem(product, request.lang)),
      );
    },
  },
  accountRoute("GET", "/products/recommendations", (request) =>
    demoJson(
      personalized(
        request.lang,
        Math.min(queryNumber(request, "size", 6), DEMO_PRODUCTS.length),
        false,
      ),
    ),
  ),
  accountRoute(
    "POST",
    "/admin/products/recommendations/latest-in-korea",
    (request) => {
      const ids = (
        readJsonBody<{ productIds: number[] }>(request).productIds ?? []
      ).map(Number);
      writeDemoState(LATEST_KEY, ids);
      return demoJson({ productCount: ids.length });
    },
  ),
  accountRoute(
    "PUT",
    "/admin/products/:productId/recommendation",
    (request) => {
      const productId = Number(request.params.productId);
      const recommended =
        readJsonBody<{ recommended: boolean }>(request).recommended === true;
      updateDemoState<number[]>(
        "member-admin-picked",
        () => [1, 2, 4, 6, 7],
        (ids) =>
          recommended
            ? [...ids.filter((id) => id !== productId), productId]
            : ids.filter((id) => id !== productId),
      );
      return demoJson({ productId, recommended });
    },
  ),
  accountRoute(
    "PUT",
    "/admin/products/:productId/recommendation-score",
    (request) =>
      demoJson({
        productId: Number(request.params.productId),
        recommendationScore: Number(
          readJsonBody<{ score: number }>(request).score ?? 0,
        ),
      }),
  ),
  accountRoute("GET", "/me/recommendation-mail", (_request, account) =>
    demoJson(mailSetting(account)),
  ),
  accountRoute("PUT", "/me/recommendation-mail", (request, account) => {
    const body = readJsonBody<{
      preferredBasis: string;
      consentSource: string;
    }>(request);
    writeDemoState<MailSetting>(mailKey(account), {
      active: true,
      preferredBasis: body.preferredBasis === "POPULAR" ? "POPULAR" : "AUTO",
      consentSource:
        body.consentSource === "MY_SURVEY" ? "MY_SURVEY" : "MYPAGE",
      consentedAt: new Date().toISOString(),
      unsubscribedAt: null,
    });
    return demoJson(mailSetting(account));
  }),
  accountRoute("DELETE", "/me/recommendation-mail", (_request, account) => {
    const current = mailSetting(account);
    writeDemoState<MailSetting>(mailKey(account), {
      active: false,
      preferredBasis: current.preferredBasis,
      consentSource: current.consentSource,
      consentedAt: current.consentedAt,
      unsubscribedAt: new Date().toISOString(),
    });
    return demoJson(mailSetting(account));
  }),
  {
    method: "GET",
    path: "/recommendation-mail/unsubscribe",
    handle: () =>
      demoJson({
        valid: true,
        maskedEmail: "mi***@example.com",
        alreadyUnsubscribed: false,
      }),
  },
  {
    method: "POST",
    path: "/recommendation-mail/unsubscribe",
    handle: unsubscribeMail,
  },
  {
    method: "POST",
    path: "/recommendation-mail/unsubscribe/one-click",
    handle: unsubscribeMail,
  },
  {
    method: "POST",
    path: "/subscriptions",
    handle: (request) => {
      const body = readJsonBody<{
        email: string;
        subscribeNewsletters: boolean;
        subscribeIssues: boolean;
      }>(request);
      const targets = [
        ...(body.subscribeNewsletters ? ["NEWSLETTER"] : []),
        ...(body.subscribeIssues ? ["ISSUE"] : []),
      ];
      return demoJson(
        {
          id: nextDemoId("member-subscription", 60),
          email: body.email ?? "visitor@example.com",
          subscribedTargets: targets,
          subscribedAt: new Date().toISOString(),
          active: true,
        },
        201,
      );
    },
  },
];
