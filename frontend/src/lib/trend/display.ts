import type { RankChange, TrendBasis, TrendCriteria, TrendRank } from "./types";

/**
 * 트렌드 화면 문구 (FR-TRD-02·04). 숫자를 사용자가 읽기 쉬운 근거 문구로 바꾼다.
 */

/** 순위 01, 02 … 처럼 두 자리로 */
export function formatRank(rank: number): string {
  return String(rank).padStart(2, "0");
}

export type RankMove = {
  change: RankChange;
  /** 화면에 보이는 짧은 표시: "▲12", "▼1", "NEW", "–" */
  text: string;
  /** 스크린 리더용 문장 */
  label: string;
};

/** 지난주 대비 순위 변동 표시 */
export function rankMove(rank: Pick<TrendRank, "rank" | "rankChange" | "previousRank">): RankMove {
  const diff = rank.previousRank === null ? 0 : Math.abs(rank.previousRank - rank.rank);
  switch (rank.rankChange) {
    case "UP":
      return { change: "UP", text: `▲${diff}`, label: `지난주보다 ${diff}계단 상승` };
    case "DOWN":
      return { change: "DOWN", text: `▼${diff}`, label: `지난주보다 ${diff}계단 하락` };
    case "NEW":
      return { change: "NEW", text: "NEW", label: "이번 주 새로 진입" };
    default:
      return { change: "SAME", text: "–", label: "지난주와 같은 순위" };
  }
}

/** 32 → "32%", 100 → "2배", 150 → "2.5배" (100% 이상은 배수로 읽는 편이 쉽다) */
function growthAmount(rate: number): string {
  if (rate >= 100) {
    const times = Math.round((rate / 100 + 1) * 10) / 10;
    return `${times}배`;
  }
  return `${Math.round(rate)}%`;
}

/** 신호 하나의 근거 문구. 32 → "검색량 32% 증가", -10 → "검색량 10% 감소" */
function signalText(name: string, rate: number): string {
  const rounded = Math.round(rate);
  if (rounded === 0) return `${name} 변화 없음`;
  if (rate < 0) return `${name} ${Math.abs(rounded)}% 감소`;
  return `${name} ${growthAmount(rate)} 증가`;
}

/** 순위 근거 (FR-TRD-04 예: "검색량 32% 증가 · 서비스 내 관심 2배 증가"). 신호가 없으면 빈 배열 */
export function growthReasons(rank: Pick<TrendRank, "searchGrowthRate" | "serviceGrowthRate">): string[] {
  const reasons: string[] = [];
  if (rank.searchGrowthRate !== null) reasons.push(signalText("검색량", rank.searchGrowthRate));
  if (rank.serviceGrowthRate !== null) reasons.push(signalText("서비스 내 관심", rank.serviceGrowthRate));
  return reasons;
}

/** 랭킹 카드의 짧은 근거: 더 많이 늘어난 신호 하나. "검색량 48%↑", "관심 2배↑". 늘어난 신호가 없으면 null */
export function shortProof(rank: Pick<TrendRank, "searchGrowthRate" | "serviceGrowthRate">): string | null {
  const search = rank.searchGrowthRate ?? -Infinity;
  const service = rank.serviceGrowthRate ?? -Infinity;
  const [name, rate] = service > search ? ["관심", service] : ["검색량", search];
  if (!(rate > 0) || Math.round(rate) === 0) return null;
  return `${name} ${growthAmount(rate)}↑`;
}

/**
 * 대상 주 이름. 월요일 날짜 기준 그 달의 몇째 주: "2026-11-09" → "11월 2주".
 * 잘못된 값이면 null.
 */
export function weekLabel(periodStart: string): string | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(periodStart);
  if (!match) return null;
  const month = Number(match[2]);
  const day = Number(match[3]);
  if (month < 1 || month > 12 || day < 1 || day > 31) return null;
  return `${month}월 ${Math.ceil(day / 7)}주`;
}

/** 기준 안내 문구. 지연이면 배너용 문구를, 아니면 "11월 2주 기준 · 매주 월요일 업데이트" */
export function basisText(basis: TrendBasis): { delayed: boolean; text: string } {
  const week = weekLabel(basis.periodStart) ?? basis.periodStart;
  return basis.delayed
    ? { delayed: true, text: `이번 주 순위 업데이트가 늦어지고 있어요. 지난 기준(${week})으로 보여드려요.` }
    : { delayed: false, text: `${week} 기준 · 매주 월요일 업데이트` };
}

/** 산정 기준 바텀시트의 항목들 (FR-TRD-04) */
export function criteriaItems(criteria: TrendCriteria): { title: string; body: string }[] {
  return [
    {
      title: "무엇을 보나요",
      body: `외부 검색량 증가율(${criteria.searchWeight}%)과 서비스 안의 조회·저장·비교·공유 증가율(${criteria.serviceWeight}%)을 합해 점수를 매겨요. 한쪽 신호가 없으면 다른 신호만으로 계산해요.`,
    },
    {
      title: "어떻게 비교하나요",
      body: `많이 팔린 정도가 아니라 지난주 관심이 직전 ${criteria.baseWeeks}주 평균보다 얼마나 늘었는지를 봐요. ${criteria.growthCap}% 이상 늘면 만점이에요.`,
    },
    {
      title: "부풀려지지 않게",
      body: `원래 관심이 아주 적던 대상은 작은 변화에도 증가율이 크게 나와서 순위에서 빼요. 같은 사람이 같은 행동을 여러 번 해도 한 주에 한 번만 세요.`,
    },
    {
      title: "광고와 섞지 않아요",
      body: "광고·협찬 제품은 순위에 넣지 않고, 운영자가 고른 제품은 순위와 따로 표시해요.",
    },
    {
      title: "언제 바뀌나요",
      body: `매주 월요일 지난주 기준으로 최대 ${criteria.maxItems}위까지 새로 매겨요. 업데이트가 늦어지면 직전 순위를 보여드려요. (산정 방식 v${criteria.methodVersion})`,
    },
  ];
}
