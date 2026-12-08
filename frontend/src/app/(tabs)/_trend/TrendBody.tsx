import Link from "next/link";

import { buttonClassName } from "@/components/ui/Button";
import { Icon } from "@/components/ui/Icon";
import { TraceId } from "@/components/ui/TraceId";
import { describeError } from "@/lib/api/errors";
import { loadBadgeState } from "@/lib/compat/badges.server";
import { loadPreferenceState } from "@/lib/search/preferences.server";
import { getTrendCriteria, getTrendIngredients, getTrendProducts } from "@/lib/trend/getTrend";
import { trendPagePath } from "@/lib/trend/paths";
import type { TrendCriteria, TrendIngredient, TrendPage, TrendProduct, TrendTab } from "@/lib/trend/types";

import { BasisNotice } from "./BasisNotice";
import { CriteriaSheet } from "./CriteriaSheet";
import { IngredientTrend } from "./IngredientTrend";
import { ProductTrend } from "./ProductTrend";

type Loaded =
  | { tab: "products"; page: TrendPage<TrendProduct> }
  | { tab: "ingredients"; page: TrendPage<TrendIngredient> };

/** 산정 기준. 못 불러와도 순위는 보여준다 (기준 링크만 숨김) */
async function loadCriteria(): Promise<TrendCriteria | null> {
  try {
    return await getTrendCriteria();
  } catch {
    return null;
  }
}

async function load(tab: TrendTab): Promise<Loaded> {
  return tab === "products"
    ? { tab, page: await getTrendProducts() }
    : { tab, page: await getTrendIngredients() };
}

/** 탭 내용: 기준 주 안내와 순위. 실패·순위 없음은 이 자리에서 안내한다 */
export async function TrendBody({ tab }: { tab: TrendTab }) {
  let loaded: Loaded;
  let criteria: TrendCriteria | null;
  try {
    [loaded, criteria] = await Promise.all([load(tab), loadCriteria()]);
  } catch (e) {
    const { message, traceId } = describeError(e);
    return (
      <div role="alert" className="mx-screen mt-8 flex flex-col items-center rounded-card bg-surface-muted px-5 py-8 text-center">
        <Icon name="alert" size={28} className="text-danger" />
        <h2 className="mt-3 text-base font-bold text-ink">트렌드를 불러오지 못했어요</h2>
        <p className="mt-1.5 text-sm text-muted">{message}</p>
        <TraceId value={traceId} className="mt-2" />
        <a href={trendPagePath(tab)} className={buttonClassName("secondary", "mt-5")}>
          다시 시도
        </a>
      </div>
    );
  }

  const { basis } = loaded.page;
  if (!basis || loaded.page.items.length === 0) {
    return (
      <div className="mx-screen mt-8 flex flex-col items-center rounded-card bg-surface-muted px-5 py-10 text-center">
        <Icon name="clock" size={28} className="text-muted" />
        <h2 className="mt-3 text-base font-bold text-ink">아직 이번 주 순위가 없어요</h2>
        <p className="mt-1.5 text-sm text-muted">매주 월요일에 지난주 관심도를 모아 순위를 매겨요.</p>
        <Link href="/search" className={buttonClassName("secondary", "mt-5")}>
          제품·성분 검색하기
        </Link>
      </div>
    );
  }

  const notice = (
    <BasisNotice basis={basis} action={criteria && <CriteriaSheet criteria={criteria} basis={basis} />} />
  );

  if (loaded.tab === "products") {
    const badgeState = await loadBadgeState(loaded.page.items.map((item) => item.product.id));
    return (
      <>
        {notice}
        <ProductTrend initial={loaded.page} badgeState={badgeState} />
      </>
    );
  }

  const preferenceState = await loadPreferenceState();
  return (
    <>
      {notice}
      <IngredientTrend
        initial={loaded.page}
        preferences={preferenceState.kind === "member" ? preferenceState.preferences : null}
        showLoginPrompt={preferenceState.kind === "guest"}
      />
    </>
  );
}
