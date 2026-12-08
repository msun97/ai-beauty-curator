/** 비교 화면을 불러오는 동안 */
export function CompareSkeleton() {
  return (
    <main aria-busy="true" aria-label="비교 정보를 불러오는 중" className="flex flex-1 flex-col gap-4 px-screen pt-2">
      <div className="h-7 w-1/3 animate-pulse rounded-sm bg-surface-muted motion-reduce:animate-none" />
      <div className="h-5 w-2/3 animate-pulse rounded-sm bg-surface-muted motion-reduce:animate-none" />
      <div className="mt-2 h-96 animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none" />
    </main>
  );
}
