import "server-only";

import { readFile } from "node:fs/promises";
import { join } from "node:path";

/**
 * 공유 미리보기 이미지(opengraph-image)용 한글 글꼴.
 * 이미지를 만드는 도구(next/og)에는 한글 글꼴이 없어 Noto Sans KR Bold(SIL OFL 1.1, assets/fonts/NotoSansKR-OFL.txt)를
 * 저장소에 두고 쓴다. 외부 서비스에 기대지 않아 늘 같은 결과가 나온다.
 * 요청과 무관한 파일이라 모듈을 처음 불러올 때 한 번만 읽는다.
 */
const notoSansKrBold = readFile(join(process.cwd(), "assets/fonts/NotoSansKR-Bold.otf"));

export async function ogFonts() {
  return [{ name: "Noto Sans KR", data: await notoSansKrBold, weight: 700 as const, style: "normal" as const }];
}
