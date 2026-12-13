import { type ServerGuidePlace, serverGuidePlaceOf } from "./archiveGuidePlaceApi";
import { imageUrlOf } from "./archiveItems";

export type FoodSection = "delivery" | "spicy" | "bbq" | "mood";

export type FoodArea =
  | "hotelDelivery"
  | "hongdae"
  | "gyeongbokgung"
  | "myeongdong"
  | "jongno"
  | "seongsu"
  | "gangnam"
  | "jamsil"
  | "mapo"
  | "itaewon";

export type FoodCountry = "taiwan" | "japan" | "usa" | "hongKong" | "thailand";

export type FoodPlaceId =
  | "friedChicken"
  | "cakeDelivery"
  | "tteokbokki"
  | "donutBox"
  | "kimchiTable"
  | "bibimbap"
  | "koreanTable"
  | "spicyNoodle"
  | "porkBelly"
  | "marketGrill"
  | "hanwooGrill"
  | "ribHouse"
  | "skyDining"
  | "diningBar"
  | "riverView"
  | "rooftopBistro";

export type FoodReviewId = "review1" | "review2" | "review3";

export type FoodCouponId = "coupon1" | "coupon2" | "coupon3";

export type FoodPlace = {
  readonly id: FoodPlaceId;
  readonly section: FoodSection;
  readonly area: FoodArea;
  readonly price: number;
  readonly discountPercent: number;
  readonly coupon: boolean;
  readonly rating: number;
  readonly reviewCount: number;
  readonly bookedCount: number;
  readonly latitude: number;
  readonly longitude: number;
  readonly imageUrl: string;
};

export type FoodReview = {
  readonly id: FoodReviewId;
  readonly placeId: FoodPlaceId;
  readonly author: string;
  readonly rating: number;
  readonly writtenAt: string;
};

export type FoodCoupon = {
  readonly id: FoodCouponId;
  readonly placeId: FoodPlaceId;
};

type PlaceRow = readonly [
  id: FoodPlaceId,
  section: FoodSection,
  area: FoodArea,
  price: number,
  discountPercent: number,
  coupon: boolean,
  rating: number,
  reviewCount: number,
  bookedCount: number,
  latitude: number,
  longitude: number,
  photo: string,
];

export const FOOD_SECTIONS: readonly FoodSection[] = ["delivery", "spicy", "bbq", "mood"];

export const FOOD_COUNTRIES: readonly FoodCountry[] = ["taiwan", "japan", "usa", "hongKong", "thailand"];

export const FOOD_RATING = 4.9;
export const FOOD_REVIEW_COUNT = 3703;
export const FOOD_HIGHLIGHT_COUNT = 8;


const placeRows: readonly PlaceRow[] = [
  ["friedChicken", "delivery", "hotelDelivery", 29000, 0, true, 4.9, 139, 905000, 37.5665, 126.978, "1562967916-eb82221dfb92"],
  ["cakeDelivery", "delivery", "hotelDelivery", 34000, 9, true, 5.0, 77, 327000, 37.5704, 126.9922, "1701086553413-28c7d408a86f"],
  ["tteokbokki", "delivery", "hotelDelivery", 17500, 0, false, 5.0, 6, 12000, 37.5572, 126.9254, "1794722689774-34b67a96b73b"],
  ["donutBox", "delivery", "hotelDelivery", 21000, 9, true, 4.8, 19, 294000, 37.5446, 127.0557, "1694195805182-c0d64124691f"],
  ["kimchiTable", "spicy", "hongdae", 7700, 0, true, 4.5, 1107, 1100000, 37.5563, 126.9236, "1540162621994-4b096ef8523b"],
  ["bibimbap", "spicy", "gyeongbokgung", 27400, 17, true, 4.2, 10306, 34000, 37.5781, 126.9707, "1718777791239-c473e9ce7376"],
  ["koreanTable", "spicy", "myeongdong", 26300, 0, true, 5.0, 7, 84000, 37.5636, 126.9869, "1761303506087-9788d0a98e87"],
  ["spicyNoodle", "spicy", "jongno", 12000, 0, false, 4.4, 58, 9000, 37.5714, 126.9918, "1713047203705-44dd7d762d0c"],
  ["porkBelly", "bbq", "myeongdong", 19700, 0, true, 4.8, 37, 202000, 37.5621, 126.9853, "1773903447504-7408156f5502"],
  ["marketGrill", "bbq", "jongno", 59200, 0, true, 4.1, 229, 217000, 37.5709, 127.0096, "1709433420601-6e473136571b"],
  ["hanwooGrill", "bbq", "seongsu", 54800, 0, false, 4.3, 94, 289000, 37.5446, 127.0561, "1504674900247-0877df9cc836"],
  ["ribHouse", "bbq", "gangnam", 43000, 5, false, 4.6, 312, 76000, 37.4979, 127.0276, "1544025162-d76694265947"],
  ["skyDining", "mood", "jamsil", 11000, 9, true, 4.6, 93, 38000, 37.5126, 127.1025, "1414235077428-338989a2e8c0"],
  ["diningBar", "mood", "gyeongbokgung", 36200, 0, false, 4.6, 119, 223000, 37.5759, 126.9769, "1517248135467-4c7edcad34c4"],
  ["riverView", "mood", "mapo", 42700, 0, true, 4.3, 601, 238000, 37.5407, 126.9469, "1783447036642-90a65ff85a0f"],
  ["rooftopBistro", "mood", "itaewon", 33000, 0, false, 4.7, 45, 18000, 37.5345, 126.9946, "1636405189493-181ecf851006"],
];

export let foodPlaces: readonly FoodPlace[] = placeRows.map(
  ([
    id,
    section,
    area,
    price,
    discountPercent,
    coupon,
    rating,
    reviewCount,
    bookedCount,
    latitude,
    longitude,
    photo,
  ]) => ({
    id,
    section,
    area,
    price,
    discountPercent,
    coupon,
    rating,
    reviewCount,
    bookedCount,
    latitude,
    longitude,
    imageUrl: imageUrlOf(photo),
  }),
);

const HIGHLIGHT_PHOTOS: readonly string[] = [
  "1741295017668-c8132acd6fc0",
  "1747228469541-f0e7f56e7ec7",
  "1760228865341-675704c22a5b",
  "1772498181580-068f0744ad17",
  "1780082755456-3a72460270ea",
  "1744870132190-5c02d3f8d9f9",
  "1783254995749-e00bc71b5d21",
  "1774428755031-0991c8901f08",
  "1766589221606-08bc21fa1acd",
  "1776797142667-dcee509ff200",
  "1709433421859-2ecb831b6eb3",
  "1750548006629-16f691ff97f6",
  "1777113310299-c3e41dec4e0f",
  "1675854784777-e9af77854a39",
  "1765021097487-6da56c1ce412",
];

const mergeFoodPlace = (place: FoodPlace, row: ServerGuidePlace | undefined): FoodPlace => {
  if (!row) return place;
  return {
    ...place,
    price: row.price,
    rating: row.rating,
    reviewCount: row.reviewCount,
    latitude: row.latitude ?? place.latitude,
    longitude: row.longitude ?? place.longitude,
    imageUrl: row.imageUrls[0] ?? place.imageUrl,
  };
};

export const applyServerFoodPlaces = (rows: readonly ServerGuidePlace[]): void => {
  foodPlaces = foodPlaces.map((place) => mergeFoodPlace(place, serverGuidePlaceOf(rows, place.id)));
};

export const foodHighlights: readonly string[] = HIGHLIGHT_PHOTOS.map(imageUrlOf);

const COUNTRY_RANKS: Readonly<Record<FoodCountry, readonly FoodPlaceId[]>> = {
  taiwan: ["kimchiTable", "marketGrill", "tteokbokki", "skyDining"],
  japan: ["bibimbap", "porkBelly", "cakeDelivery", "diningBar"],
  usa: ["friedChicken", "hanwooGrill", "ribHouse", "rooftopBistro"],
  hongKong: ["koreanTable", "riverView", "kimchiTable", "donutBox"],
  thailand: ["spicyNoodle", "tteokbokki", "porkBelly", "friedChicken"],
};

export const foodPlaceOf = (id: FoodPlaceId): FoodPlace => {
  const found = foodPlaces.find((place) => place.id === id);
  if (!found) throw new Error(`K-푸드 견본 장소를 찾을 수 없습니다. id=${id}`);
  return found;
};

export const foodPlacesIn = (section: FoodSection): readonly FoodPlace[] =>
  foodPlaces.filter((place) => place.section === section);

export const foodRankingOf = (country: FoodCountry): readonly FoodPlace[] => COUNTRY_RANKS[country].map(foodPlaceOf);

export const foodReviews: readonly FoodReview[] = [
  { id: "review1", placeId: "kimchiTable", author: "kaya", rating: 5, writtenAt: "2026-12-06" },
  { id: "review2", placeId: "tteokbokki", author: "wonhang", rating: 5, writtenAt: "2026-12-03" },
  { id: "review3", placeId: "donutBox", author: "lina", rating: 5, writtenAt: "2026-11-30" },
];

export const foodCoupons: readonly FoodCoupon[] = [
  { id: "coupon1", placeId: "koreanTable" },
  { id: "coupon2", placeId: "diningBar" },
  { id: "coupon3", placeId: "cakeDelivery" },
];
