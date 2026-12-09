import Link from "next/link";

import { buttonClassName } from "@/components/ui/Button";
import { ErrorState } from "@/components/ui/ErrorState";

/** 담은 제품이 없을 때 */
export function EmptyCompare() {
  return (
    <ErrorState
      icon="columns"
      title="비교할 제품이 없어요"
      description={"상품 상세에서 '비교에 담기'를 누르면\n최대 3개까지 나란히 비교할 수 있어요."}
      actions={
        <>
          <Link href="/search" className={buttonClassName("primary")}>
            제품 찾아보기
          </Link>
          <Link href="/" className={buttonClassName("secondary")}>
            트렌드 보러 가기
          </Link>
        </>
      }
    />
  );
}
