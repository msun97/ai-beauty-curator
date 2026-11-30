import Link from "next/link";

import { buttonClassName } from "@/components/ui/Button";
import { ErrorState } from "@/components/ui/ErrorState";

/** 없거나 판매를 멈춰 숨긴 상품 (notFound()). 뒤로 가기 헤더는 (detail) 레이아웃에 남는다 */
export default function ProductNotFound() {
  return (
    <ErrorState
      icon="search"
      title="상품을 찾을 수 없어요"
      description={"삭제됐거나 더 이상 보여주지 않는 상품이에요.\n검색에서 다른 상품을 찾아보세요."}
      actions={
        <Link href="/search" className={buttonClassName("primary")}>
          검색하러 가기
        </Link>
      }
    />
  );
}
