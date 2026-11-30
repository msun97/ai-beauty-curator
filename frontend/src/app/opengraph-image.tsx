import { OG_CONTENT_TYPE, OG_SIZE, ogCardResponse } from "@/lib/og/card";
import { SITE } from "@/lib/site";

/**
 * 사이트 기본 공유 미리보기 (FR-SHR-02). 홈·검색처럼 따로 정하지 않은 페이지가 이어받는다.
 * 요청 데이터를 쓰지 않아 빌드 때 한 번 만들어 둔다.
 */
export const alt = `${SITE.name} - ${SITE.tagline}`;
export const size = OG_SIZE;
export const contentType = OG_CONTENT_TYPE;

export default async function Image() {
  return ogCardResponse({
    title: SITE.tagline,
    meta: "유행하는 제품과 성분이 내 피부에 맞는지, 왜 맞는지까지",
  });
}
