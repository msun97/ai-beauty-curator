import Link from "next/link";

import { buttonClassName } from "@/components/ui/Button";
import { Icon } from "@/components/ui/Icon";

/** 저장한 제품이 없을 때 (시안 "저장 빈 상태") */
export function EmptySaved() {
  return (
    <section className="flex flex-1 flex-col items-center justify-center py-16 text-center">
      <div className="flex size-16 items-center justify-center rounded-full bg-brand-light text-brand">
        <Icon name="bookmark" size={30} />
      </div>
      <h2 className="mt-5 text-xl font-bold">아직 저장한 제품이 없어요</h2>
      <p className="mt-2 text-sm text-muted">
        마음에 드는 제품의 북마크를 눌러
        <br />
        한곳에 모아보세요.
      </p>
      <Link href="/" className={buttonClassName("primary", "mt-8")}>
        트렌드 보러 가기
      </Link>
    </section>
  );
}
