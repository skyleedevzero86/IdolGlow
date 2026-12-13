export const koArchiveTexts = {
  "closing.news":
    "일정과 장소는 바뀔 수 있습니다. 방문하기 전에 한 번 더 확인해 주세요.",
  "closing.travel":
    "계절과 요일에 따라 운영 시간과 값이 달라질 수 있습니다. 떠나기 전에 최신 정보를 확인해 주세요.",
  "closing.glow":
    "과정과 수강료는 기관마다 다릅니다. 신청하기 전에 모집 일정과 준비물을 확인해 주세요.",
  "closing.guide":
    "절차와 요금은 바뀔 수 있습니다. 이용하기 전에 공식 안내를 함께 확인해 주세요.",
  "article.fallbackOpening": "{title}. {tags}을 중심으로 정리했습니다.",
  "school.intro1":
    "{name}은 해외에서 온 학습자가 한국어와 공연 예술을 함께 배울 수 있도록 짠 과정입니다. 수업은 수준별 반으로 나뉘고 한 반은 열다섯 명 안팎으로 운영합니다.",
  "school.intro2":
    "학기마다 말하기와 듣기, 읽기와 쓰기 수업을 고르게 배치하고 주마다 한 번 문화 체험 수업을 엽니다. 처음 오는 학습자는 개강 전에 반 배정 시험을 봅니다.",
  "school.curriculum1": "1단계: 한글과 기초 인사, 자기소개",
  "school.curriculum2": "2단계: 일상 대화와 짧은 글 읽기",
  "school.curriculum3": "3단계: 공연과 방송에서 자주 쓰는 표현",
  "school.curriculum4": "4단계: 발표와 토론, 긴 글 쓰기",
  "school.strength1":
    "수준별 반 배정으로 처음 배우는 학습자도 따라갈 수 있습니다.",
  "school.strength2":
    "학기 중 문화 체험 수업을 따로 신청하지 않아도 들을 수 있습니다.",
  "school.strength3": "수료 뒤 다음 학기 등록 일정을 미리 안내합니다.",
  "school.caution1":
    "신청 기간이 끝나기 전에 정원이 차면 접수가 일찍 마감될 수 있습니다.",
  "school.caution2": "신청 수수료는 접수 뒤 돌려받을 수 없습니다.",
  "school.caution3":
    "학기 일정과 등록금은 학교 사정에 따라 바뀔 수 있으니 신청 전에 다시 확인해 주세요.",
  "school.caution4": "체류 자격과 관련된 서류는 신청자가 직접 준비해야 합니다.",
  "course.capacity": "한 반 12명",
  "course.time": "주 2회, 한 번에 90분",
  "course.place": "서울 마포구 연습실",
  "course.supplies": "편한 옷과 실내용 운동화",
  "course.intro1":
    "{title}. 처음 배우는 분도 따라올 수 있도록 기초부터 차례로 진행하는 강좌입니다.",
  "course.intro2":
    "수업은 소규모 반으로 운영하고 회마다 지난 시간에 배운 내용을 먼저 복습합니다. 마지막 주에는 배운 내용을 짧게 발표하는 시간이 있습니다.",
  "course.week1": "기본 자세와 호흡, 몸 풀기",
  "course.week2": "기초 동작과 박자 익히기",
  "course.week3": "짧은 구간을 이어서 연습하기",
  "course.week4": "전체를 맞춰 보고 발표하기",
  "course.caution1":
    "수업 시작 10분 전까지 도착해 주세요. 늦으면 준비 운동에 함께하기 어렵습니다.",
  "course.caution2": "정원이 차면 신청이 일찍 마감될 수 있습니다.",
  "course.caution3": "수업 일정과 수강료는 운영 사정에 따라 바뀔 수 있습니다.",
  "course.tip1": "수업 뒤 20분만 복습해도 다음 시간에 훨씬 편합니다.",
  "course.tip2": "연습하는 모습을 찍어 두면 자세를 스스로 고치기 좋습니다.",
  "course.tip3": "물과 작은 수건을 챙기면 쉬는 시간에 도움이 됩니다.",
  "course.faq1q": "처음 배우는데 들어도 되나요?",
  "course.faq1a":
    "네. 기초부터 차례로 진행하므로 경험이 없어도 들을 수 있습니다.",
  "course.faq2q": "한국어를 잘 못해도 괜찮나요?",
  "course.faq2a":
    "동작을 보여 주며 진행하고 쉬운 표현을 씁니다. 필요한 안내는 영어로도 드립니다.",
  "course.faq3q": "수업을 한 번 빠지면 어떻게 하나요?",
  "course.faq3a":
    "다음 수업 앞부분에 복습 시간이 있어 빠진 내용을 따라올 수 있습니다.",
} as const;

export type ArchiveTextKey = keyof typeof koArchiveTexts;

export type ArchiveItemText = {
  readonly title: string;
  readonly summary: string;
  readonly tags: readonly string[];
};

export type ArchiveLocale = {
  readonly formatLabels: Readonly<Record<string, string>>;
  readonly items: Readonly<Record<string, ArchiveItemText>>;
  readonly schoolNames: Readonly<Record<string, string>>;
  readonly texts: Readonly<Record<ArchiveTextKey, string>>;
};

export const koArchiveLocale: ArchiveLocale = {
  formatLabels: {},
  items: {},
  schoolNames: {},
  texts: koArchiveTexts,
};
