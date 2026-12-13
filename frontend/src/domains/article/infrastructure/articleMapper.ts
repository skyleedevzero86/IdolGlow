import { createArticle } from "../domain/Article";
import { intlLocaleNow, translateNow } from "../../../ui/i18n/I18nProvider";
import type { MessageKey } from "../../../ui/i18n/messages";
import type {
  Article,
  ArticleDTO,
  ArticleDetailViewModel,
  ArticleViewModel,
  CategoryType,
} from "../domain/article.types";

const toCategoryType = (category: string): CategoryType => {
  const categoryMap: Record<string, CategoryType> = {
    exhibition: "exhibition",
    performance: "performance",
    exchange: "exchange",
    archive: "archive",
    video: "video",
    event: "event",
    전시: "exhibition",
    공연: "performance",
    "행사·교류": "exchange",
    아카이브: "archive",
    비디오: "video",
    이벤트: "event",
  };
  return categoryMap[category.toLowerCase()] || "exhibition";
};

const CATEGORY_LABEL_KEYS: Record<CategoryType, MessageKey> = {
  exhibition: "article.category.exhibition",
  performance: "article.category.performance",
  exchange: "article.category.exchange",
  archive: "article.category.archive",
  video: "article.category.video",
  event: "article.category.event",
};

const getCategoryLabel = (category: CategoryType): string => translateNow(CATEGORY_LABEL_KEYS[category]);

const COMPACT_FROM = 1000;

const formatCount = (count: number): string =>
  new Intl.NumberFormat(intlLocaleNow(), {
    notation: count >= COMPACT_FROM ? "compact" : "standard",
    maximumFractionDigits: 1,
  }).format(count);

const formatDate = (date: Date): string =>
  new Intl.DateTimeFormat(intlLocaleNow(), { year: "numeric", month: "2-digit", day: "2-digit" }).format(date);

export const mapDTOToEntity = (dto: ArticleDTO): Article => {
  return createArticle({
    id: dto.id,
    title: dto.title,
    excerpt: dto.excerpt,
    content: dto.content,
    thumbnailUrl: dto.thumbnailUrl,
    category: toCategoryType(dto.category),
    volume: dto.volume,
    publishDate: new Date(dto.publishDate),
    tags: dto.tags,
    viewCount: dto.viewCount,
    likeCount: dto.likeCount,
    authorName: dto.authorName,
  });
};

export const mapEntityToViewModel = (entity: Article): ArticleViewModel => ({
  id: entity.id,
  title: entity.title,
  excerpt: entity.excerpt,
  thumbnailUrl: entity.thumbnailUrl,
  categoryLabel: getCategoryLabel(entity.category),
  categoryType: entity.category,
  volumeLabel: `Vol. ${entity.volume}`,
  publishDateFormatted: formatDate(entity.publishDate),
  tags: entity.tags,
  viewCountFormatted: formatCount(entity.viewCount),
  likeCount: entity.likeCount,
  likeCountFormatted: formatCount(entity.likeCount),
});

export const mapEntityToDetailViewModel = (entity: Article): ArticleDetailViewModel => ({
  ...mapEntityToViewModel(entity),
  content: entity.content,
  authorName: entity.authorName,
});

export const mapDTOsToViewModels = (dtos: readonly ArticleDTO[]): ArticleViewModel[] =>
  dtos.map(mapDTOToEntity).map(mapEntityToViewModel);
