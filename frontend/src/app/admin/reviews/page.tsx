import type { Metadata } from "next";

import { ReviewAnalysisPanel } from "./ReviewAnalysisPanel";
import { ReviewImportPanel } from "./ReviewImportPanel";
import { ReviewManager } from "./ReviewManager";

export const metadata: Metadata = { title: "리뷰 관리" };

export default function AdminReviewsPage() {
  return (
    <div className="grid gap-6 lg:grid-cols-[1fr_360px]">
      <ReviewManager />
      <div className="flex flex-col gap-6">
        <ReviewAnalysisPanel />
        <ReviewImportPanel />
      </div>
    </div>
  );
}
