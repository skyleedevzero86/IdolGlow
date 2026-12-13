export type IssueCategoryKey =
  | 'exhibition'
  | 'performance'
  | 'forum'
  | 'event'
  | 'article'
  | 'video';

export interface RelatedIssueContent {
  readonly id: string;
  readonly title: string;
  readonly category: IssueCategoryKey;
  readonly imageUrl: string;
}

export interface IssueArticleSection {
  readonly id: string;
  readonly heading?: string;
  readonly paragraphs: readonly string[];
  readonly note?: string;
}

export interface IssueArticle {
  readonly id: string;
  readonly slug: string;
  readonly issueSlug: string;
  readonly volume: number;
  readonly issueDate: string;
  readonly title: string;
  readonly kicker: string;
  readonly summary: string;
  readonly heroImageUrl: string;
  readonly cardImageUrl: string;
  readonly category: IssueCategoryKey;
  readonly formatLabel: string;
  readonly tags: readonly string[];
  readonly authorName: string;
  readonly authorEmail: string;
  readonly creditLine: string;
  readonly highlightQuote?: string;
  readonly sections: readonly IssueArticleSection[];
  readonly relatedContents: readonly RelatedIssueContent[];
}

export interface IssueVolume {
  readonly id: string;
  readonly slug: string;
  readonly volume: number;
  readonly issueDate: string;
  readonly coverImageUrl: string;
  readonly teaser: string;
  readonly articles: readonly IssueArticle[];
}

export const ISSUE_CATEGORY_LABELS: Record<IssueCategoryKey, string> = {
  exhibition: '전시',
  performance: '공연',
  forum: '교육·포럼',
  event: '행사·교류',
  article: '아티클',
  video: '비디오',
};

const relatedShowcase: readonly RelatedIssueContent[] = [
  {
    id: 'related-adhd',
    title: 'ADHD, 상상력의 분출과 경계 없는 도전',
    category: 'article',
    imageUrl:
      'https://images.unsplash.com/photo-1516321318423-f06f85e504b3?auto=format&fit=crop&w=900&q=80',
  },
  {
    id: 'related-songo',
    title: '끊임없이 생성하는 신비감과 송고미',
    category: 'article',
    imageUrl:
      'https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?auto=format&fit=crop&w=900&q=80',
  },
  {
    id: 'related-sculpture',
    title: '공잔안 : 현대조각과 공예 사이',
    category: 'article',
    imageUrl:
      'https://images.unsplash.com/photo-1459908676235-d5f02a50184b?auto=format&fit=crop&w=900&q=80',
  },
];

const createGenericSections = (topic: string): readonly IssueArticleSection[] => [
  {
    id: `${topic}-section-1`,
    heading: '기획 포인트',
    paragraphs: [
      `${topic}는 이번 호가 다루는 전시·공연·교육 소식을 한 장면으로 묶어 전합니다.`,
      '현장을 찾은 관객의 반응과 기획자가 준비 과정에서 고민한 지점을 차례로 따라가 봅니다.',
    ],
  },
  {
    id: `${topic}-section-2`,
    heading: '함께 보면 좋은 이야기',
    paragraphs: [
      '같은 호에 실린 다른 기사와 이어서 읽으면 프로그램 사이의 연결이 더 잘 보입니다.',
      '다음 호에서는 이번에 소개한 프로그램의 뒷이야기와 참여자 인터뷰를 이어서 싣습니다.',
    ],
  },
];

const volume101Articles: readonly IssueArticle[] = [
  {
    id: 'vol101-article-01',
    slug: 'language-of-being-beyond-fragments',
    issueSlug: 'vol-101',
    volume: 101,
    issueDate: '2026.03.',
    title: '파편, 결핍이 아닌 존재의 언어로',
    kicker: '《파편의 파편: 박치호·정광희》전',
    summary:
      '우리는 대개 부서지고 깨진 것을 쓸모없다고 여긴다. 하지만 완전히 산산조각이 나고 나서야 비로소 숨겨진 본연의 모습을 발견할 수 있다면 어떨까? 두 작가는 깨진 조각을 결핍이 아닌 새로운 시작으로 읽어 낸다.',
    heroImageUrl:
      'https://images.unsplash.com/photo-1516321497487-e288fb19713f?auto=format&fit=crop&w=1400&q=80',
    cardImageUrl:
      'https://images.unsplash.com/photo-1516321497487-e288fb19713f?auto=format&fit=crop&w=900&q=80',
    category: 'exhibition',
    formatLabel: '비디오',
    tags: ['설치미술', '파편의파편', '박치호', '정광희', '지역작가협력전시', '동시대미술'],
    authorName: '노시영',
    authorEmail: 'nayeongso@daum.net',
    creditLine: 'Video 디자인아이엠 촬영감독 왕채영',
    highlightQuote: '"당신은 어떤 문장을 적고 싶나요?" 한 권의 책이 된 전시, 《파편의 파편》',
    sections: [
      {
        id: 'fragment-section-1',
        heading: '깨진 것의 언어를 다시 읽기',
        paragraphs: [
          '반면, 정광희 작가에게 “파편”은 고정관념의 틀을 벗어나기 위한 의도적인 행위의 산물이다. 작품은 부서짐을 결핍으로 보지 않고, 새로운 감각과 관계가 시작되는 틈으로 해석한다.',
          '먹물을 가득 채운 달항아리를 공중에서 낙하시킨 퍼포먼스는 파괴처럼 보이지만, 작가에게 이는 오히려 새로운 생성의 시작이다. 흘러나간 먹물과 깨진 조각들은 예측할 수 없는 방향으로 번져가며 새 의미의 자리를 만든다.',
        ],
      },
      {
        id: 'fragment-section-2',
        heading: '전시 동선과 체험 설계',
        paragraphs: [
          '전시장은 입구의 대형 설치 작품에서 시작해 두 작가의 방을 차례로 지나 마지막 기록 공간에서 끝나도록 짜였다.',
          '관객은 입구에서 전시의 맥락을 먼저 만나고, 가운데 공간에서 작품을 가까이 들여다본 뒤, 마지막 방에서 자신의 문장을 한 줄 남기게 된다.',
        ],
        note: '* 작가는 파편을 “깨뜨릴 파(破), 조각 편(片)”의 뜻 그대로, 깨뜨려야 비로소 얻는 조각으로 설명한다.',
      },
      {
        id: 'fragment-section-3',
        heading: '전시가 남긴 질문',
        paragraphs: [
          '전시는 답을 내놓기보다 질문을 건넨다. 부서진 뒤에 남는 것은 무엇이고, 우리는 그 조각으로 무엇을 다시 만들 수 있는가.',
          '전시장을 나서는 관객의 손에는 각자가 적은 문장이 실린 작은 책 한 권이 들려 있다.',
        ],
      },
    ],
    relatedContents: relatedShowcase,
  },
  {
    id: 'vol101-article-02',
    slug: 'wednesday-theater-cultural-prescription',
    issueSlug: 'vol-101',
    volume: 101,
    issueDate: '2026.03.',
    title: '한 주의 중심에서 만난 문화 처방전,  수요극장',
    kicker: '상영 프로그램 큐레이션',
    summary:
      '수요극장은 관객의 한 주에 리듬을 만들어주는 반복 프로그램이다. 영화 상영에 짧은 해설과 관객과의 대화를 더해 수요일 저녁을 채운다.',
    heroImageUrl:
      'https://images.unsplash.com/photo-1503095396549-807759245b35?auto=format&fit=crop&w=1400&q=80',
    cardImageUrl:
      'https://images.unsplash.com/photo-1503095396549-807759245b35?auto=format&fit=crop&w=900&q=80',
    category: 'performance',
    formatLabel: '아티클',
    tags: ['수요극장', '라파치니의정원', '문화처방', '상영프로그램'],
    authorName: ' 편집부',
    authorEmail: 'idolglow@',
    creditLine: 'Photo  아카이브',
    sections: createGenericSections(' 수요극장'),
    relatedContents: relatedShowcase,
  },
  {
    id: 'vol101-article-03',
    slug: 'asia-garden-culture-program',
    issueSlug: 'vol-101',
    volume: 101,
    issueDate: '2026.03.',
    title: ' 아시아 예술체험 <아시아의 정원문화>',
    kicker: '교육·포럼 프로그램',
    summary:
      '아시아 여러 나라의 정원 문화를 직접 만들고 가꾸며 배우는 체험 프로그램이다. 아이와 어른이 함께 참여할 수 있다.',
    heroImageUrl:
      'https://images.unsplash.com/photo-1466692476868-aef1dfb1e735?auto=format&fit=crop&w=1400&q=80',
    cardImageUrl:
      'https://images.unsplash.com/photo-1466692476868-aef1dfb1e735?auto=format&fit=crop&w=900&q=80',
    category: 'forum',
    formatLabel: '아티클',
    tags: ['아시아예술체험', '아시아정원문화', '교육프로그램', '체험학습'],
    authorName: '이수민',
    authorEmail: 'academy@',
    creditLine: 'Photo 프로그램 운영팀',
    sections: createGenericSections('아시아의 정원문화'),
    relatedContents: relatedShowcase,
  },
  {
    id: 'vol101-article-04',
    slug: 'what-era-of-asia-are-we-living',
    issueSlug: 'vol-101',
    volume: 101,
    issueDate: '2026.03.',
    title: '아시아, 우리는 지금 어떤 시대를 살고 있는가? : 《2026  NEXT 아시아 신진작가전》',
    kicker: '신진작가전 미리보기',
    summary:
      '아시아의 젊은 작가들이 지금 이 시대를 어떻게 바라보는지 묻는 전시다. 개막에 앞서 참여 작가와 주요 작품을 미리 살펴본다.',
    heroImageUrl:
      'https://images.unsplash.com/photo-1517048676732-d65bc937f952?auto=format&fit=crop&w=1400&q=80',
    cardImageUrl:
      'https://images.unsplash.com/photo-1517048676732-d65bc937f952?auto=format&fit=crop&w=900&q=80',
    category: 'exhibition',
    formatLabel: '아티클',
    tags: ['NEXT', '아시아신진작가전', '기획전시', '동시대담론'],
    authorName: '조해원',
    authorEmail: 'curation@',
    creditLine: 'Photo 전시기획팀',
    sections: createGenericSections(' NEXT 아시아 신진작가전'),
    relatedContents: relatedShowcase,
  },
  {
    id: 'vol101-article-05',
    slug: 'bridge-market-linking-people-and-culture',
    issueSlug: 'vol-101',
    volume: 101,
    issueDate: '2026.03.',
    title: '사람과 문화를 잇는 다리,  ‘별별브릿지마켓’',
    kicker: '행사·교류 현장 스케치',
    summary:
      '지역 창작자와 시민이 한자리에 모인 별별브릿지마켓 현장을 사진으로 전한다. 물건보다 이야기가 먼저 오간 하루였다.',
    heroImageUrl:
      'https://images.unsplash.com/photo-1489515217757-5fd1be406fef?auto=format&fit=crop&w=1400&q=80',
    cardImageUrl:
      'https://images.unsplash.com/photo-1489515217757-5fd1be406fef?auto=format&fit=crop&w=900&q=80',
    category: 'event',
    formatLabel: '아티클',
    tags: ['별별브릿지마켓', '플리마켓', '문화교류', '현장스케치'],
    authorName: '김보라',
    authorEmail: 'event@',
    creditLine: 'Photo 행사운영팀',
    sections: createGenericSections('별별브릿지마켓'),
    relatedContents: relatedShowcase,
  },
  {
    id: 'vol101-article-06',
    slug: 'spring-library-at-acc',
    issueSlug: 'vol-101',
    volume: 101,
    issueDate: '2026.03.',
    title: '봄에 만나는  도서관',
    kicker: '행사·교류 큐레이션',
    summary:
      '도서관과 아카이브성 콘텐츠는 정보성 문구가 많기 때문에 카드에서는 제목과 키워드를 간결하게 보여주고, 상세에서는 안내 문구를 섹션형 본문으로 풀어내는 방식이 적합하다.',
    heroImageUrl:
      'https://images.unsplash.com/photo-1512820790803-83ca734da794?auto=format&fit=crop&w=1400&q=80',
    cardImageUrl:
      'https://images.unsplash.com/photo-1512820790803-83ca734da794?auto=format&fit=crop&w=900&q=80',
    category: 'event',
    formatLabel: '아티클',
    tags: ['도서관', '큐레이션', '문화정보원', '북큐레이션'],
    authorName: '정다은',
    authorEmail: 'library@',
    creditLine: 'Photo 문화정보원',
    sections: createGenericSections(' 도서관'),
    relatedContents: relatedShowcase,
  },
];

const volume100Articles: readonly IssueArticle[] = [
  {
    id: 'vol100-article-01',
    slug: 'artificial-you-exhibition',
    issueSlug: 'vol-100',
    volume: 100,
    issueDate: '2026.01.',
    title: '인공지능이라는 거울 앞에 선 당신(Artificial You)',
    kicker: 'Vol.100 특집',
    summary:
      '100호를 맞아 인공지능과 예술의 관계를 특집으로 다룬다. 기계가 만든 이미지 앞에서 우리는 무엇을 보게 되는지 묻는다.',
    heroImageUrl:
      'https://images.unsplash.com/photo-1516321318423-f06f85e504b3?auto=format&fit=crop&w=1400&q=80',
    cardImageUrl:
      'https://images.unsplash.com/photo-1516321318423-f06f85e504b3?auto=format&fit=crop&w=900&q=80',
    category: 'exhibition',
    formatLabel: '비디오',
    tags: ['ArtificialYou', 'AI전시', '키비주얼', '100호특집'],
    authorName: ' 편집부',
    authorEmail: 'idolglow@',
    creditLine: 'Design  크리에이티브팀',
    sections: createGenericSections('Artificial You'),
    relatedContents: relatedShowcase,
  },
  {
    id: 'vol100-article-02',
    slug: 'saturday-stage',
    issueSlug: 'vol-100',
    volume: 100,
    issueDate: '2026.01.',
    title: '아시아의 영웅, 오늘의 무대에 서다 –  국제협력공연 <세메테이>',
    kicker: '공연 리뷰',
    summary:
      '공연 리뷰형 콘텐츠는 긴 제목과 공연 사진이 같이 노출되므로 카드의 정보 밀도와 상세 상단의 타이포가 중요하다.',
    heroImageUrl:
      'https://images.unsplash.com/photo-1503095396549-807759245b35?auto=format&fit=crop&w=1400&q=80',
    cardImageUrl:
      'https://images.unsplash.com/photo-1503095396549-807759245b35?auto=format&fit=crop&w=900&q=80',
    category: 'performance',
    formatLabel: '아티클',
    tags: ['국제협력공연', '세메테이', '공연리뷰', '영웅서사'],
    authorName: '김지원',
    authorEmail: 'theater@',
    creditLine: 'Photo 공연예술팀',
    sections: createGenericSections('국제협력공연 세메테이'),
    relatedContents: relatedShowcase,
  },
  {
    id: 'vol100-article-03',
    slug: 'little-heroes-of-light',
    issueSlug: 'vol-100',
    volume: 100,
    issueDate: '2026.01.',
    title: '“2025년 를 빛낸 작은 영웅들”',
    kicker: '행사·교류 스토리',
    summary:
      '한 해 동안 무대 뒤와 전시장 곳곳에서 묵묵히 자리를 지킨 사람들의 이야기를 사진과 함께 돌아본다.',
    heroImageUrl:
      'https://images.unsplash.com/photo-1489515217757-5fd1be406fef?auto=format&fit=crop&w=1400&q=80',
    cardImageUrl:
      'https://images.unsplash.com/photo-1489515217757-5fd1be406fef?auto=format&fit=crop&w=900&q=80',
    category: 'event',
    formatLabel: '아티클',
    tags: ['연말결산', '작은영웅들', '운영기록', '현장'],
    authorName: '서윤아',
    authorEmail: 'event@',
    creditLine: 'Photo 행사운영팀',
    sections: createGenericSections('를 빛낸 작은 영웅들'),
    relatedContents: relatedShowcase,
  },
  {
    id: 'vol100-article-04',
    slug: 'osongsoo-korean-colors',
    issueSlug: 'vol-100',
    volume: 100,
    issueDate: '2026.01.',
    title: '오송은 – 가장 한국적인 색으로 자연과의 조화를 노래하다',
    kicker: '전시 인터뷰',
    summary:
      '전통 색을 오늘의 감각으로 풀어내는 작가를 작업실에서 만났다. 색을 고르는 기준과 자연에서 얻는 영감을 들었다.',
    heroImageUrl:
      'https://images.unsplash.com/photo-1459908676235-d5f02a50184b?auto=format&fit=crop&w=1400&q=80',
    cardImageUrl:
      'https://images.unsplash.com/photo-1459908676235-d5f02a50184b?auto=format&fit=crop&w=900&q=80',
    category: 'exhibition',
    formatLabel: '아티클',
    tags: ['작가인터뷰', '한국색채', '자연', '전시기획'],
    authorName: '최현지',
    authorEmail: 'curation@',
    creditLine: 'Photo 전시기획팀',
    sections: createGenericSections('오송은 인터뷰'),
    relatedContents: relatedShowcase,
  },
  {
    id: 'vol100-article-05',
    slug: 'residency-results-and-recovery',
    issueSlug: 'vol-100',
    volume: 100,
    issueDate: '2026.01.',
    title: '<2025  공연 레지던시 결과발표회> - 예술과 회복력',
    kicker: '공연 레지던시',
    summary:
      '프로그램형 콘텐츠에서는 기간, 장소, 참여자 정보가 중요하므로 백엔드에서도 별도 메타 컬럼을 갖는 편이 운영에 유리하다.',
    heroImageUrl:
      'https://images.unsplash.com/photo-1493225457124-a3eb161ffa5f?auto=format&fit=crop&w=1400&q=80',
    cardImageUrl:
      'https://images.unsplash.com/photo-1493225457124-a3eb161ffa5f?auto=format&fit=crop&w=900&q=80',
    category: 'performance',
    formatLabel: '아티클',
    tags: ['공연레지던시', '결과발표회', '회복력', '프로그램기록'],
    authorName: '문예진',
    authorEmail: 'theater@',
    creditLine: 'Photo 공연예술팀',
    sections: createGenericSections(' 공연 레지던시'),
    relatedContents: relatedShowcase,
  },
  {
    id: 'vol100-article-06',
    slug: 'our-home-asia',
    issueSlug: 'vol-100',
    volume: 100,
    issueDate: '2026.01.',
    title: '<우리 모두의 집, 아시아>',
    kicker: '행사·교류 리뷰',
    summary:
      '교류형 콘텐츠는 행사 기록과 메시지 전달이 함께 중요하다. 카드에서 제목이 돋보이면서도 해시태그가 과하지 않게 보이는 구성을 확인할 수 있다.',
    heroImageUrl:
      'https://images.unsplash.com/photo-1512820790803-83ca734da794?auto=format&fit=crop&w=1400&q=80',
    cardImageUrl:
      'https://images.unsplash.com/photo-1512820790803-83ca734da794?auto=format&fit=crop&w=900&q=80',
    category: 'event',
    formatLabel: '아티클',
    tags: ['우리모두의집', '아시아', '문화교류', '프로그램리뷰'],
    authorName: '박수연',
    authorEmail: 'event@',
    creditLine: 'Photo 문화교류팀',
    sections: createGenericSections('우리 모두의 집, 아시아'),
    relatedContents: relatedShowcase,
  },
];

export const mockIssues: readonly IssueVolume[] = [
  {
    id: 'issue-vol-101',
    slug: 'vol-101',
    volume: 101,
    issueDate: '2026.03.',
    coverImageUrl:
      'https://images.unsplash.com/photo-1516321497487-e288fb19713f?auto=format&fit=crop&w=1200&q=80',
    teaser:
      '전시, 공연, 교육, 행사 소식을 한 권에 담은 101호입니다.',
    articles: volume101Articles,
  },
  {
    id: 'issue-vol-100',
    slug: 'vol-100',
    volume: 100,
    issueDate: '2026.01.',
    coverImageUrl:
      'https://images.unsplash.com/photo-1516321318423-f06f85e504b3?auto=format&fit=crop&w=1200&q=80',
    teaser:
      '100호를 기념해 인공지능과 예술을 주제로 엮은 특집호입니다.',
    articles: volume100Articles,
  },
];

const cloneIssue = (baseIssue: IssueVolume, volume: number, issueDate: string): IssueVolume => ({
  ...baseIssue,
  id: `issue-vol-${volume}`,
  slug: `vol-${volume}`,
  volume,
  issueDate,
  teaser: `Vol.${volume}에 실린 전시, 공연, 교육, 행사 소식을 모았습니다.`,
  articles: baseIssue.articles.map((article, index) => ({
    ...article,
    id: `vol${volume}-article-${String(index + 1).padStart(2, '0')}`,
    slug: `${article.slug}-vol-${volume}`,
    issueSlug: `vol-${volume}`,
    volume,
    issueDate,
  })),
});

export const mockIssueFeed: readonly IssueVolume[] = [
  ...mockIssues,
  cloneIssue(mockIssues[0], 99, '2025.12.'),
  cloneIssue(mockIssues[1], 98, '2025.11.'),
  cloneIssue(mockIssues[0], 97, '2025.10.'),
  cloneIssue(mockIssues[1], 96, '2025.09.'),
];

export const getIssueBySlug = (issueSlug: string): IssueVolume | undefined =>
  mockIssueFeed.find(issue => issue.slug === issueSlug);

export const getIssueArticleBySlug = (
  issueSlug: string,
  articleSlug: string
): IssueArticle | undefined =>
  getIssueBySlug(issueSlug)?.articles.find(article => article.slug === articleSlug);
