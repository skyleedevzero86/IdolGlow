import type { ArticleDTO } from "../../domains/article/domain/article.types";
import { readUiLang, type UiLang } from "../../ui/i18n/uiLangStorage";

export type MockArticleText = {
  readonly title: string;
  readonly excerpt: string;
  readonly content: string;
  readonly tags: readonly string[];
  readonly authorName: string;
};

export const mockArticleTranslations: Readonly<
  Record<string, Partial<Record<Exclude<UiLang, "ko">, MockArticleText>>>
> = {
  "article-001": {
    en: {
      title: "Culture and Art in the Digital Age: A New Paradigm",
      excerpt:
        "Where artificial intelligence meets art, what future of creativity can we imagine? We explore how digital technology is shaping artistic creation.",
      content: `
      <h2>The Digital Revolution Meets Art</h2>
      <p>In the 21st century, digital technology is transforming every area of artistic creation. New technologies such as artificial intelligence, virtual reality, and augmented reality are giving artists unprecedented tools and redefining the very idea of creation.</p>

      <h3>AI and the Boundaries of Creativity</h3>
      <p>As AI-generated images and music draw more attention, the debate over what "creation" means is heating up. Is AI a tool, a collaborator, or a new kind of artist? This question is one of the key challenges the art world will have to answer.</p>

      <h3>Reinterpreting Asian Culture Digitally</h3>
      <p>Traditional Asian culture and art are being reinterpreted through digital technology. Artists are actively turning traditional paintings into interactive art and traditional music into digital soundscapes.</p>
    `,
      tags: ["Digital art", "AI", "Future of art", "Creation"],
      authorName: "Kim Ye-sul",
    },
    ja: {
      title: "デジタル時代の文化芸術：新たなパラダイム",
      excerpt:
        "人工知能と芸術が出会う接点で、私たちはどのような創作の未来を描けるのでしょうか。デジタル技術が芸術創作に与える影響を探ります。",
      content: `
      <h2>デジタル革命と芸術の融合</h2>
      <p>21世紀に入り、デジタル技術は芸術創作のあらゆる領域を変えつつあります。人工知能、仮想現実、拡張現実といった新しい技術がアーティストにかつてない道具をもたらし、創作という概念そのものを再定義しています。</p>

      <h3>AIと創作の境界</h3>
      <p>近年、AIが生成した画像や音楽が注目を集めるにつれ、「創作」の定義をめぐる議論が活発になっています。AIは道具なのか、協力者なのか、それとも新しい形のアーティストなのか。この問いは、これから芸術界が向き合うべき重要な課題です。</p>

      <h3>アジア文化のデジタルな再解釈</h3>
      <p>アジアの伝統文化と芸術が、デジタル技術によって新たに解釈されています。伝統絵画をインタラクティブアートに、伝統音楽をデジタルサウンドスケープに変える試みが盛んに行われています。</p>
    `,
      tags: ["デジタルアート", "AI", "未来の芸術", "創作"],
      authorName: "キム・イェスル",
    },
    zh: {
      title: "数字时代的文化艺术：新的范式",
      excerpt: "在人工智能与艺术交汇之处，我们能描绘出怎样的创作未来？本文探讨数字技术对艺术创作的影响。",
      content: `
      <h2>数字革命与艺术的融合</h2>
      <p>进入21世纪，数字技术正在改变艺术创作的各个领域。人工智能、虚拟现实、增强现实等新技术为艺术家提供了前所未有的工具，也在重新定义创作这一概念本身。</p>

      <h3>AI与创作的边界</h3>
      <p>随着AI生成的图像和音乐受到关注，关于"创作"定义的争论日益激烈。AI是工具、合作者，还是一种新形式的艺术家？这是艺术界今后必须解答的重要课题。</p>

      <h3>亚洲文化的数字化再诠释</h3>
      <p>亚洲的传统文化与艺术正借助数字技术获得新的诠释。将传统绘画转化为互动艺术、将传统音乐转化为数字声景的尝试正在积极展开。</p>
    `,
      tags: ["数字艺术", "AI", "未来艺术", "创作"],
      authorName: "金艺术",
    },
  },
  "article-002": {
    en: {
      title: "Asian Performing Arts Today: A Dialogue Between Tradition and the Contemporary",
      excerpt:
        "We visited the stages where traditional performing arts from across Asia are being reimagined with a contemporary sensibility. Moments of collaboration beyond borders.",
      content: `
      <h2>Recreating Tradition for Today</h2>
      <p>Asian performing arts have a long history and deep traditions. Korean pansori, Japanese Noh, Chinese Peking opera, Indian Kathakali, and other traditional performances each carry their own aesthetics and philosophy.</p>

      <h3>Collaboration Beyond Borders</h3>
      <p>Today, Asian performing artists collaborate actively across national and genre boundaries. New experiments, such as pairing traditional instruments with electronic music or blending Eastern and Western dance, offer audiences fresh experiences.</p>
    `,
      tags: ["Performance", "Traditional arts", "Asia", "Collaboration"],
      authorName: "Lee Mun-hwa",
    },
    ja: {
      title: "アジア舞台芸術の今：伝統と現代の対話",
      excerpt:
        "アジア各国の伝統舞台芸術が現代的な感覚で再解釈される現場を取材しました。境界を越える協働の瞬間です。",
      content: `
      <h2>伝統の現代的な再創造</h2>
      <p>アジアの舞台芸術は長い歴史と深い伝統を持っています。韓国のパンソリ、日本の能、中国の京劇、インドのカタカリなど、各国の伝統芸能はそれぞれ独自の美学と哲学を宿しています。</p>

      <h3>境界を越える協働</h3>
      <p>今日、アジアの舞台芸術家たちは国境やジャンルの垣根を越えて活発に協働しています。伝統楽器と電子音楽の組み合わせ、東洋舞踊と西洋舞踊の融合といった新たな試みが、観客に新鮮な体験を届けています。</p>
    `,
      tags: ["公演", "伝統芸術", "アジア", "コラボレーション"],
      authorName: "イ・ムンファ",
    },
    zh: {
      title: "亚洲表演艺术的今天：传统与现代的对话",
      excerpt: "我们走访了亚洲各国传统表演艺术以现代视角被重新诠释的现场，记录跨越边界的合作瞬间。",
      content: `
      <h2>传统的现代再创造</h2>
      <p>亚洲表演艺术拥有悠久的历史和深厚的传统。韩国的盘索里、日本的能乐、中国的京剧、印度的卡塔卡利等各国传统表演，都蕴含着独特的美学与哲学。</p>

      <h3>跨越边界的合作</h3>
      <p>如今，亚洲的表演艺术家们跨越国界与类型的界限积极合作。传统乐器与电子音乐的结合、东方舞蹈与西方舞蹈的融合等新尝试，为观众带来了新鲜的体验。</p>
    `,
      tags: ["演出", "传统艺术", "亚洲", "合作"],
      authorName: "李文化",
    },
  },
  "article-003": {
    en: {
      title: "New Horizons in Cultural Exchange: International Cooperation Projects",
      excerpt:
        "We look at the achievements and future vision of the international cultural exchange projects led by IdolGlow.",
      content: `
      <h2>Building a Global Cultural Network</h2>
      <p>Cultural exchange aims to go beyond one-off events and build a sustainable network. Through cooperation with cultural institutions across Asia, we are forming long-term partnerships.</p>

      <h3>Results of the Exchange</h3>
      <p>Artists from more than 20 countries took part in last year's international exchange projects, and 10 co-created works were presented.</p>
    `,
      tags: ["International exchange", "Cooperation", "Network", "Global"],
      authorName: "Park Hyeop-ryeok",
    },
    ja: {
      title: "文化交流の新たな地平：国際協力プロジェクト",
      excerpt: "IdolGlowが主導する国際文化交流プロジェクトの成果と将来のビジョンを紹介します。",
      content: `
      <h2>グローバル文化ネットワークの構築</h2>
      <p>文化交流は単なるイベントにとどまらず、持続可能なネットワークの構築を目指しています。アジア各国の文化機関との協力を通じて、長期的なパートナーシップを築いています。</p>

      <h3>交流の成果</h3>
      <p>昨年実施した国際交流プロジェクトには20か国以上のアーティストが参加し、10本の共同創作作品が発表されました。</p>
    `,
      tags: ["国際交流", "協力", "ネットワーク", "グローバル"],
      authorName: "パク・ヒョムニョク",
    },
    zh: {
      title: "文化交流的新视野：国际合作项目",
      excerpt: "回顾IdolGlow主导的国际文化交流项目的成果与未来愿景。",
      content: `
      <h2>构建全球文化网络</h2>
      <p>文化交流不止于单纯的活动，而是以构建可持续的网络为目标。我们通过与亚洲各国文化机构的合作，建立长期的伙伴关系。</p>

      <h3>交流成果</h3>
      <p>在去年开展的国际交流项目中，来自20多个国家的艺术家参与其中，共发表了10部联合创作作品。</p>
    `,
      tags: ["国际交流", "合作", "网络", "全球"],
      authorName: "朴协力",
    },
  },
  "article-004": {
    en: {
      title: "A Feast of Light and Color: Special Media Art Exhibition",
      excerpt: "Media artworks made with light turn the exhibition space into a place for new experiences.",
      content: `
      <h2>A New World Drawn with Light</h2>
      <p>This special exhibition presents media artworks themed on light and color. Works using a range of technologies, including LEDs, projection mapping, and lasers, offer visitors an immersive experience.</p>
    `,
      tags: ["Media art", "Exhibition", "Light", "Immersive"],
      authorName: "Choi Mi-di-eo",
    },
    ja: {
      title: "光と色の饗宴：メディアアート特別展",
      excerpt: "光を素材にしたメディアアート作品が、展示空間を新たな体験の場へと変えます。",
      content: `
      <h2>光で描く新しい世界</h2>
      <p>本特別展では、光と色をテーマにしたメディアアート作品を紹介します。LED、プロジェクションマッピング、レーザーなどさまざまな技術を用いた作品が、来場者に没入型の体験を提供します。</p>
    `,
      tags: ["メディアアート", "展示", "光", "没入型"],
      authorName: "チェ・ミディオ",
    },
    zh: {
      title: "光与色的盛宴：媒体艺术特展",
      excerpt: "以光为素材的媒体艺术作品，将展览空间变为全新的体验场所。",
      content: `
      <h2>用光描绘的新世界</h2>
      <p>本次特展展出以光与色为主题的媒体艺术作品。运用LED、投影映射、激光等多种技术的作品，为观众带来沉浸式体验。</p>
    `,
      tags: ["媒体艺术", "展览", "光", "沉浸式"],
      authorName: "Choi Mi-di-eo",
    },
  },
  "article-005": {
    en: {
      title: "Results of the Young Artist Development Program",
      excerpt:
        "A summary of one year of results from the program that discovers and nurtures the next generation of cultural and artistic talent.",
      content: `
      <h2>Nurturing the Artists of the Future</h2>
      <p>The Young Artist Development Program gives talented young artists studio space, mentoring, and opportunities to present their work. This year, 10 of the 50 participants went on to hold solo exhibitions.</p>
    `,
      tags: ["Young artists", "Development", "Program", "Talent discovery"],
      authorName: "Jeong Yuk-seong",
    },
    ja: {
      title: "若手アーティスト育成プログラムの成果発表",
      excerpt: "次世代の文化芸術人材を発掘・育成するプログラムの1年間の成果をまとめました。",
      content: `
      <h2>未来のアーティストを育てる</h2>
      <p>若手アーティスト育成プログラムは、才能ある若いアーティストに創作スペース、メンタリング、発表の機会を提供しています。今年は参加者50名のうち10名が個展を開催するという成果を上げました。</p>
    `,
      tags: ["若手アーティスト", "育成", "プログラム", "人材発掘"],
      authorName: "チョン・ユクソン",
    },
    zh: {
      title: "青年艺术家培养项目成果发布",
      excerpt: "整理了发掘和培养下一代文化艺术人才的项目一年来的成果。",
      content: `
      <h2>培养未来的艺术家</h2>
      <p>青年艺术家培养项目为有才华的年轻艺术家提供创作空间、导师指导和展示机会。今年，50名参与者中有10人成功举办了个展。</p>
    `,
      tags: ["青年艺术家", "培养", "项目", "人才发掘"],
      authorName: "郑育成",
    },
  },
  "article-006": {
    en: {
      title: "Rediscovering Traditional Music: A Gugak Orchestra Concert",
      excerpt: "Traditional Korean instruments meet a modern orchestra to create a new sound.",
      content: `
      <h2>Harmony of East and West</h2>
      <p>A special concert where traditional Korean instruments such as the gayageum, geomungo, and daegeum blend with Western instruments such as the violin and cello. It is a new attempt to break down the boundaries between tradition and the contemporary, and between East and West.</p>
    `,
      tags: ["Gugak", "Orchestra", "Traditional music", "Fusion"],
      authorName: "Han Eum-ak",
    },
    ja: {
      title: "伝統音楽の再発見：国楽オーケストラ公演",
      excerpt: "韓国の伝統楽器と現代のオーケストラが出会い、新しいサウンドを生み出します。",
      content: `
      <h2>東洋と西洋のハーモニー</h2>
      <p>伽耶琴（カヤグム）、玄琴（コムンゴ）、大笒（テグム）などの韓国伝統楽器と、バイオリンやチェロなどの西洋楽器が調和する特別な公演です。伝統と現代、東洋と西洋の境界を取り払う新たな試みです。</p>
    `,
      tags: ["国楽", "オーケストラ", "伝統音楽", "融合"],
      authorName: "ハン・ウマク",
    },
    zh: {
      title: "重新发现传统音乐：国乐管弦乐团演出",
      excerpt: "韩国传统乐器与现代管弦乐团相遇，创造出全新的声音。",
      content: `
      <h2>东西方的和声</h2>
      <p>这是一场伽倻琴、玄琴、大笒等韩国传统乐器与小提琴、大提琴等西洋乐器交融的特别演出，是打破传统与现代、东方与西方界限的全新尝试。</p>
    `,
      tags: ["国乐", "管弦乐团", "传统音乐", "融合"],
      authorName: "韩音乐",
    },
  },
};

export function localizeMockArticle(article: ArticleDTO): ArticleDTO {
  const lang = readUiLang();
  if (lang === "ko") return article;
  const text = mockArticleTranslations[article.id]?.[lang];
  return text ? { ...article, ...text } : article;
}
