import { type ServerGuidePlace, serverGuidePlaceOf } from "./archiveGuidePlaceApi";
import { imageUrlOf } from "./archiveItems";

export type AreaRegionId =
  | "seoul"
  | "busan"
  | "gyeonggi"
  | "incheon"
  | "gyeongbuk"
  | "daegu"
  | "jeonbuk"
  | "gyeongnam"
  | "chungbuk";

export type AreaDistrictId =
  | "jongno"
  | "jung"
  | "mapo"
  | "seodaemun"
  | "gangnam"
  | "seocho"
  | "seongdong"
  | "songpa"
  | "yeongdeungpo"
  | "yongsan"
  | "gwangjin"
  | "gangseo"
  | "dongjak"
  | "gwanak"
  | "dongdaemunGu"
  | "seongbuk";

export type AreaId =
  | "gyeongbokgung"
  | "myeongdong"
  | "hongdae"
  | "gangnam"
  | "seongsu"
  | "jamsil"
  | "yeouido"
  | "yongsan"
  | "dongdaemun"
  | "apgujeong"
  | "konkuk"
  | "gwanghwamun"
  | "gimpoAirport"
  | "namdaemun"
  | "namsan"
  | "noryangjin"
  | "bukchon"
  | "snu"
  | "seoulStation"
  | "seochon"
  | "sinchon"
  | "anguk"
  | "yeonnam"
  | "euljiro"
  | "ewha"
  | "changdeokgung"
  | "cheongnyangni"
  | "chungmuro"
  | "hapjeong"
  | "daehangno"
  | "haeundae"
  | "gwangalli"
  | "seomyeon"
  | "nampo"
  | "gijang"
  | "songdoBusan"
  | "suwon"
  | "yongin"
  | "paju"
  | "gapyeong"
  | "incheonAirport"
  | "songdoIncheon"
  | "gyeongju"
  | "dongseongno"
  | "jeonju"
  | "jinhae"
  | "danyang";

export type AreaSpot = {
  readonly id: AreaId;
  readonly latitude: number;
  readonly longitude: number;
  readonly districts: readonly AreaDistrictId[];
  readonly thingCount: number;
};

export type AreaRegion = {
  readonly id: AreaRegionId;
  readonly latitude: number;
  readonly longitude: number;
  readonly mapLevel: number;
  readonly imageUrl: string;
  readonly areas: readonly AreaSpot[];
};

type SpotRow = readonly [id: AreaId, latitude: number, longitude: number, districts: readonly AreaDistrictId[]];

type RegionRow = readonly [
  id: AreaRegionId,
  latitude: number,
  longitude: number,
  mapLevel: number,
  photo: string,
  spots: readonly SpotRow[],
];

export const AREA_TAG_ORDERS = [1, 2, 3] as const;
export const AREA_POPULAR_COUNT = 6;

const THING_BASE = 8;
const THING_STEP = 37;
const THING_RANGE = 190;

const SEOUL_SPOTS: readonly SpotRow[] = [
  ["gyeongbokgung", 37.5796, 126.977, ["jongno"]],
  ["myeongdong", 37.5636, 126.9869, ["jung"]],
  ["hongdae", 37.5563, 126.9236, ["mapo", "seodaemun"]],
  ["gangnam", 37.4979, 127.0276, ["gangnam", "seocho"]],
  ["seongsu", 37.5446, 127.0557, ["seongdong"]],
  ["jamsil", 37.5133, 127.1001, ["songpa"]],
  ["yeouido", 37.5219, 126.9245, ["yeongdeungpo"]],
  ["yongsan", 37.5299, 126.9648, ["yongsan"]],
  ["dongdaemun", 37.5712, 127.0095, ["jongno", "jung"]],
  ["apgujeong", 37.527, 127.0286, ["gangnam", "seocho"]],
  ["konkuk", 37.5404, 127.0692, ["gwangjin", "seongdong"]],
  ["gwanghwamun", 37.572, 126.9769, ["jongno", "jung"]],
  ["gimpoAirport", 37.5587, 126.8026, ["gangseo"]],
  ["namdaemun", 37.5599, 126.9753, ["jung"]],
  ["namsan", 37.5512, 126.9882, ["jung", "yongsan"]],
  ["noryangjin", 37.5133, 126.9426, ["dongjak"]],
  ["bukchon", 37.5826, 126.9836, ["jongno"]],
  ["snu", 37.4812, 126.9527, ["gwanak"]],
  ["seoulStation", 37.5547, 126.9707, ["yongsan", "jung"]],
  ["seochon", 37.579, 126.969, ["jongno"]],
  ["sinchon", 37.5559, 126.9368, ["mapo", "seodaemun"]],
  ["anguk", 37.5765, 126.9855, ["jongno"]],
  ["yeonnam", 37.5627, 126.925, ["seodaemun", "mapo"]],
  ["euljiro", 37.5662, 126.991, ["jongno", "jung"]],
  ["ewha", 37.5568, 126.946, ["mapo", "seodaemun"]],
  ["changdeokgung", 37.5794, 126.991, ["jongno"]],
  ["cheongnyangni", 37.5804, 127.047, ["dongdaemunGu", "seongbuk"]],
  ["chungmuro", 37.5612, 126.9945, ["jung"]],
  ["hapjeong", 37.5495, 126.9139, ["mapo"]],
  ["daehangno", 37.5822, 127.0019, ["jongno"]],
];

const regionRows: readonly RegionRow[] = [
  ["seoul", 37.5512, 126.9882, 9, "1546874177-9e664107314e", SEOUL_SPOTS],
  [
    "busan",
    35.1796,
    129.0756,
    9,
    "1541417904950-b855846fe074",
    [
      ["haeundae", 35.1587, 129.1604, []],
      ["gwangalli", 35.1532, 129.1187, []],
      ["seomyeon", 35.1578, 129.0595, []],
      ["nampo", 35.0979, 129.0347, []],
      ["gijang", 35.2445, 129.2222, []],
      ["songdoBusan", 35.0756, 129.0171, []],
    ],
  ],
  [
    "gyeonggi",
    37.4138,
    127.5183,
    11,
    "1548115184-bc6544d06a58",
    [
      ["suwon", 37.2866, 127.0118, []],
      ["yongin", 37.2411, 127.1776, []],
      ["paju", 37.76, 126.78, []],
      ["gapyeong", 37.8315, 127.5096, []],
    ],
  ],
  [
    "incheon",
    37.4563,
    126.7052,
    10,
    "1542296332-2e4473faf563",
    [
      ["incheonAirport", 37.4602, 126.4407, []],
      ["songdoIncheon", 37.3894, 126.6439, []],
    ],
  ],
  ["gyeongbuk", 36.4919, 128.8889, 12, "1535189043414-47a3c49a0bed", [["gyeongju", 35.8562, 129.2247, []]]],
  ["daegu", 35.8714, 128.6014, 9, "1513407030348-c983a97b98d8", [["dongseongno", 35.8694, 128.5957, []]]],
  ["jeonbuk", 35.7175, 127.153, 12, "1766662538760-cc691c4713b9", [["jeonju", 35.8151, 127.153, []]]],
  ["gyeongnam", 35.4606, 128.2132, 12, "1551632811-561732d1e306", [["jinhae", 35.1493, 128.6596, []]]],
  ["chungbuk", 36.8, 127.7, 12, "1503220317375-aaad61436b1b", [["danyang", 36.9846, 128.3655, []]]],
];

const spotOf = ([id, latitude, longitude, districts]: SpotRow, index: number): AreaSpot => ({
  id,
  latitude,
  longitude,
  districts,
  thingCount: THING_BASE + ((index * THING_STEP) % THING_RANGE),
});

export let areaRegions: readonly AreaRegion[] = regionRows.map(
  ([id, latitude, longitude, mapLevel, photo, spots]) => ({
    id,
    latitude,
    longitude,
    mapLevel,
    imageUrl: imageUrlOf(photo),
    areas: spots.map(spotOf),
  }),
);

type Position = { readonly latitude: number; readonly longitude: number };

const positionOf = (row: ServerGuidePlace | undefined, fallback: Position): Position => ({
  latitude: row?.latitude ?? fallback.latitude,
  longitude: row?.longitude ?? fallback.longitude,
});

const mergeRegion = (
  region: AreaRegion,
  regions: readonly ServerGuidePlace[],
  spots: readonly ServerGuidePlace[],
): AreaRegion => {
  const row = serverGuidePlaceOf(regions, region.id);
  return {
    ...region,
    ...positionOf(row, region),
    imageUrl: row?.imageUrls[0] ?? region.imageUrl,
    areas: region.areas.map((spot) => ({ ...spot, ...positionOf(serverGuidePlaceOf(spots, spot.id, region.id), spot) })),
  };
};

export const applyServerAreas = (regions: readonly ServerGuidePlace[], spots: readonly ServerGuidePlace[]): void => {
  areaRegions = areaRegions.map((region) => mergeRegion(region, regions, spots));
};

export const areaRegionOf = (regionId: string | undefined): AreaRegion | null =>
  areaRegions.find((region) => region.id === regionId) ?? null;

export const areaRegionPath = (regionId: AreaRegionId): string => `/archive/areas/${regionId}`;

export const areaSpotOf = (region: AreaRegion, areaId: string | undefined): AreaSpot | null =>
  region.areas.find((area) => area.id === areaId) ?? null;

export const areaSpotPath = (regionId: AreaRegionId, areaId: AreaId): string => `/archive/areas/${regionId}/${areaId}`;

export const AREA_LIST_PATH = "/archive?tab=guide&sub=hotAreas";
