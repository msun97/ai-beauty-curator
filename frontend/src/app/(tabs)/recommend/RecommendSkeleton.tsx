/** 추천을 불러오는 동안의 자리 표시 */
export function RecommendSkeleton({ withTabs = true, label = "추천을 불러오는 중" }: { withTabs?: boolean; label?: string }) {
  return (
    <div aria-busy="true" aria-label={label} className="flex flex-col">
      {withTabs && (
        <div className="mt-5 flex gap-2 px-screen">
          {[0, 1, 2, 3].map((i) => (
            <div key={i} className="h-11 w-16 rounded-full bg-surface-muted" />
          ))}
        </div>
      )}
      <div className="mt-5 flex flex-col gap-3 px-screen">
        <div className="h-14 rounded-md bg-surface-muted" />
        {[0, 1, 2].map((i) => (
          <div key={i} className="h-28 animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none" />
        ))}
      </div>
    </div>
  );
}
