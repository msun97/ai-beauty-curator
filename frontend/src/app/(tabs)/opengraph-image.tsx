import { OG_CONTENT_TYPE, OG_SIZE } from "@/lib/og/card";
import { SITE } from "@/lib/site";

import RootImage from "../opengraph-image";

/*
 * 홈 공유 이미지. 홈 페이지가 openGraph(og:url)를 지정하면 루트 폴더의 이미지가 빠지므로,
 * 상품·성분 페이지처럼 같은 폴더에 두고 루트 이미지를 그대로 쓴다.
 */
export const alt = `${SITE.name} - ${SITE.tagline}`;
export const size = OG_SIZE;
export const contentType = OG_CONTENT_TYPE;

export default function Image() {
  return RootImage();
}
