import { type ServerGuidePlace, serverGuidePlaceOf } from "./archiveGuidePlaceApi";
import { imageUrlOf } from "./archiveItems";

export type MetroCategory = "food" | "beauty" | "experience" | "stay" | "spot";

export type MetroPlaceId =
  | "chickenBistro"
  | "grillHouse"
  | "soupKitchen"
  | "dessertCafe"
  | "hairSalon"
  | "skinClinic"
  | "cookingClass"
  | "danceStudio"
  | "hanokStay"
  | "cityHotel"
  | "photoStreet"
  | "nightMarket";

export type MetroPlace = {
  readonly id: MetroPlaceId;
  readonly category: MetroCategory;
  readonly price: number;
  readonly memberPrice: number;
  readonly fromPrice: boolean;
  readonly coupon: boolean;
  readonly rating: number;
  readonly reviewCount: number;
  readonly viewCount: number;
  readonly wishCount: number;
  readonly imageUrls: readonly string[];
};

export type MetroReview = {
  readonly id: "review1" | "review2" | "review3" | "review4";
  readonly author: string;
  readonly country: "taiwan" | "thailand" | "france" | "japan";
  readonly rating: number;
  readonly writtenAt: string;
};

type PlaceRow = readonly [
  id: MetroPlaceId,
  category: MetroCategory,
  price: number,
  fromPrice: boolean,
  coupon: boolean,
  rating: number,
  reviewCount: number,
  viewCount: number,
  wishCount: number,
];

export const METRO_CATEGORIES: readonly MetroCategory[] = [
  "food",
  "beauty",
  "experience",
  "stay",
  "spot",
];

const MEMBER_RATE = 0.95;
const PRICE_UNIT = 100;
const MIN_DISTANCE = 300;
const DISTANCE_RANGE = 2900;
const STATION_STEP = 37;
const PLACE_STEP = 610;

const GALLERIES: Readonly<Record<MetroPlaceId, readonly string[]>> = {
  chickenBistro: [
    "1624153064067-566cae78993d",
    "1730900737724-5b752e1ed3dd",
    "1767065703660-7f14b6e29210",
    "1766589221324-656419e4c844",
    "1566918214014-a3b3e0132267",
  ],
  grillHouse: [
    "1767974758964-511146fb186a",
    "1708388064672-6536507fdf6e",
    "1677029969065-c9f4003a9ad5",
    "1759150595639-d128196ab6b3",
    "1548150914-c9f19106dbf6",
  ],
  soupKitchen: [
    "1785735364482-0979a960c625",
    "1746718547557-1a0e05bed94b",
    "1709433420624-832e2264c346",
    "1645530656505-1b8a4057889b",
    "1795943638825-5f415a01dd2b",
  ],
  dessertCafe: [
    "1680090966795-06fdd0e7046b",
    "1601205741712-b261aff33a7d",
    "1601204158346-f747ed4fc92d",
    "1624878359797-3fa83912b96a",
    "1787774792208-f5dc6a0b9792",
  ],
  hairSalon: [
    "1634449571010-02389ed0f9b0",
    "1761839256791-6a93f89fb8b0",
    "1580618672591-eb180b1a973f",
    "1781450090585-1a511b7066d9",
    "1633681926022-84c23e8cb2d6",
  ],
  skinClinic: [
    "1570172619644-dfd03ed5d881",
    "1761718210089-ba3bb5ccb54f",
    "1552693673-1bf958298935",
    "1731514771613-991a02407132",
    "1782159981439-b99dfb84f4b8",
  ],
  cookingClass: [
    "1763570645098-371723617ee9",
    "1683624328172-88fb24625ec1",
    "1653233797467-1a528819fd4f",
    "1556910103-1c02745aae4d",
    "1514986888952-8cd320577b68",
  ],
  danceStudio: [
    "1533106958148-daaeab8b83fe",
    "1761882619891-6529ff92df0a",
    "1601643157105-cfbc55da8fab",
    "1586211070543-61ae1ad4a665",
    "1590803296627-e9ed27c410a0",
  ],
  hanokStay: [
    "1670735411734-c9725326de3f",
    "1703825864792-5880081beaaf",
    "1653230676634-eab0cd6c56b1",
    "1712085114210-93ec844ee041",
    "1632908782949-9460f0776347",
  ],
  cityHotel: [
    "1631049552057-403cdb8f0658",
    "1711059985570-4c32ed12a12c",
    "1765547090903-348b711f0eee",
    "1782890790046-2aefb0b503cb",
    "1778205015308-1ed324aea202",
  ],
  photoStreet: [
    "1794228773616-488c197b497f",
    "1688690332877-cb8c85c182e6",
    "1793645901397-fdfa24acb082",
    "1597258741991-09fe45d1a408",
    "1768006238345-1d515dea8953",
  ],
  nightMarket: [
    "1761530439353-eed2b5718f9d",
    "1788571040091-9dc5c8ee6384",
    "1769648162268-6d21a4915536",
    "1761530481145-ff0a52e9e6ee",
    "1764147385132-ec0797858456",
  ],
};

const placeRows: readonly PlaceRow[] = [
  ["chickenBistro", "food", 30000, false, false, 3.9, 280, 5200, 26],
  ["grillHouse", "food", 26000, true, true, 4.5, 1037, 15400, 112],
  ["soupKitchen", "food", 15000, true, false, 4.5, 10, 980, 8],
  ["dessertCafe", "food", 7500, true, false, 4.6, 5, 640, 4],
  ["hairSalon", "beauty", 44000, true, true, 5.0, 86, 25300, 61],
  ["skinClinic", "beauty", 99000, true, false, 4.7, 17, 3100, 19],
  ["cookingClass", "experience", 100000, true, true, 5.0, 9, 2400, 33],
  ["danceStudio", "experience", 60000, false, false, 4.8, 134, 8700, 77],
  ["hanokStay", "stay", 170000, true, true, 4.9, 70, 43200, 208],
  ["cityHotel", "stay", 128000, true, false, 4.4, 74, 12100, 45],
  ["photoStreet", "spot", 0, false, false, 4.7, 15, 6900, 52],
  ["nightMarket", "spot", 0, false, false, 4.2, 489, 38600, 140],
];

const memberPriceOf = (price: number): number => Math.round((price * MEMBER_RATE) / PRICE_UNIT) * PRICE_UNIT;

const galleryOf = (id: MetroPlaceId): readonly string[] =>
  GALLERIES[id].map((photo) => imageUrlOf(photo));

export let metroPlaces: readonly MetroPlace[] = placeRows.map(
  (
    [
      id,
      category,
      price,
      fromPrice,
      coupon,
      rating,
      reviewCount,
      viewCount,
      wishCount,
    ],
  ) => ({
    id,
    category,
    price,
    memberPrice: memberPriceOf(price),
    fromPrice,
    coupon,
    rating,
    reviewCount,
    viewCount,
    wishCount,
    imageUrls: galleryOf(id),
  }),
);

const mergeMetroPlace = (place: MetroPlace, row: ServerGuidePlace | undefined): MetroPlace => {
  if (!row) return place;
  return {
    ...place,
    price: row.price,
    memberPrice: memberPriceOf(row.price),
    rating: row.rating,
    reviewCount: row.reviewCount,
    imageUrls: row.imageUrls.length > 0 ? row.imageUrls : place.imageUrls,
  };
};

export const applyServerMetroPlaces = (rows: readonly ServerGuidePlace[]): void => {
  metroPlaces = metroPlaces.map((place) => mergeMetroPlace(place, serverGuidePlaceOf(rows, place.id)));
};

export const metroReviews: readonly MetroReview[] = [
  {
    id: "review1",
    author: "lan",
    country: "taiwan",
    rating: 5,
    writtenAt: "2026-08-15",
  },
  {
    id: "review2",
    author: "raul21",
    country: "thailand",
    rating: 4,
    writtenAt: "2026-08-06",
  },
  {
    id: "review3",
    author: "tiara72360",
    country: "france",
    rating: 5,
    writtenAt: "2026-07-28",
  },
  {
    id: "review4",
    author: "haruka",
    country: "japan",
    rating: 5,
    writtenAt: "2026-07-11",
  },
];

export const metroPlaceOf = (placeId: string | undefined): MetroPlace | null =>
  metroPlaces.find((place) => place.id === placeId) ?? null;

const stationSeedOf = (stationCd: string): number =>
  Array.from(stationCd).reduce(
    (seed, letter) => seed * 31 + letter.charCodeAt(0),
    7,
  ) % DISTANCE_RANGE;

export const metroDistanceOf = (stationCd: string, place: MetroPlace): number =>
  MIN_DISTANCE +
  ((stationSeedOf(stationCd) * STATION_STEP +
    metroPlaces.indexOf(place) * PLACE_STEP) %
    DISTANCE_RANGE);

export const metroPlacesNear = (
  stationCd: string,
  category: MetroCategory,
): readonly MetroPlace[] =>
  metroPlaces
    .filter((place) => place.category === category)
    .sort(
      (a, b) => metroDistanceOf(stationCd, a) - metroDistanceOf(stationCd, b),
    );

export const similarMetroPlaces = (place: MetroPlace): readonly MetroPlace[] =>
  metroPlaces
    .filter((other) => other.id !== place.id)
    .sort(
      (a, b) =>
        Number(b.category === place.category) -
        Number(a.category === place.category),
    );
