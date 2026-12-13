import { memo } from 'react';
import type { ArticleViewModel } from "../../../domains/article/domain/article.types";
import { ArticleCard, type ArticleCardLikeTarget } from '../ArticleCard/ArticleCard';
import styles from './VolumeSection.module.css';
import { useI18n } from '../../i18n/I18nProvider';
import { useContentTranslations } from '../../i18n/useContentTranslations';

export interface VolumeSectionCard {
  readonly article: ArticleViewModel;
  readonly linkTo?: string;
  readonly likeTarget?: ArticleCardLikeTarget;
}

interface VolumeSectionProps {
  readonly volume: number | null;
  readonly date?: string;
  readonly cards: readonly VolumeSectionCard[];
}

export const VolumeSection = memo<VolumeSectionProps>(({ volume, date, cards }) => {
  const { t } = useI18n();
  const translations = useContentTranslations(
    'ARTICLE',
    cards.map(card => (card.likeTarget?.type === 'ARTICLE' ? card.likeTarget.key : null)),
  );
  const headingId = volume !== null ? `volume-${volume}` : undefined;
  return (
    <section className={styles.section} aria-labelledby={headingId} aria-label={headingId ? undefined : t('home.trendArticles')}>
      {volume !== null ? (
        <header className={styles.header}>
          <h2 className={styles.volume} id={headingId}>
            Vol.<span className={styles.volumeNumber}>{volume}</span>
          </h2>
          {date ? <span className={styles.date}>{date}</span> : null}
        </header>
      ) : null}

      <div className={styles.grid}>
        {cards.map(card => (
          <ArticleCard
            key={card.article.id}
            article={card.article}
            linkTo={card.linkTo}
            likeTarget={card.likeTarget}
            translation={card.likeTarget?.type === 'ARTICLE' ? translations(card.likeTarget.key) : undefined}
          />
        ))}
      </div>
    </section>
  );
});

VolumeSection.displayName = 'VolumeSection';

export default VolumeSection;
