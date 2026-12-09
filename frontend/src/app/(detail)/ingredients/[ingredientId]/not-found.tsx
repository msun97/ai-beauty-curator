import Link from "next/link";

import { buttonClassName } from "@/components/ui/Button";
import { ErrorState } from "@/components/ui/ErrorState";

/** 없는 성분 (notFound()). 뒤로 가기 헤더는 (detail) 레이아웃에 남는다 */
export default function IngredientNotFound() {
  return (
    <ErrorState
      icon="search"
      title="성분을 찾을 수 없어요"
      description={"주소가 바뀌었거나 없는 성분이에요.\n검색에서 성분 이름이나 다른 이름으로 찾아보세요."}
      actions={
        <Link href="/search?tab=ingredients" className={buttonClassName("primary")}>
          성분 검색하러 가기
        </Link>
      }
    />
  );
}
