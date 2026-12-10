import type { Metadata } from "next";

import { CollectionHistory } from "./CollectionHistory";
import { TrendKeywordManager } from "./TrendKeywordManager";

export const metadata: Metadata = { title: "트렌드 관리" };

export default function AdminTrendsPage() {
  return (
    <div className="flex flex-col gap-6">
      <TrendKeywordManager />
      <CollectionHistory />
    </div>
  );
}
