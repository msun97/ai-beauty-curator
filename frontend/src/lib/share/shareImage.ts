import "client-only";

/** 이미지 공유 결과: 공유 창을 띄움, 공유 창을 닫음, 공유할 수 없어 저장함 */
export type ShareImageResult = "shared" | "cancelled" | "downloaded";

/**
 * 휴대폰처럼 파일을 공유할 수 있으면 기본 공유 창을 띄우고, 아니면(데스크톱 등) 이미지를 내려받는다.
 * 공유 창을 사용자가 닫은 것은 오류가 아니다.
 */
export async function shareImage(blob: Blob, fileName: string, title: string): Promise<ShareImageResult> {
  const file = new File([blob], fileName, { type: blob.type });
  if (typeof navigator.canShare === "function" && navigator.canShare({ files: [file] })) {
    try {
      await navigator.share({ files: [file], title });
      return "shared";
    } catch (e) {
      if (e instanceof DOMException && e.name === "AbortError") return "cancelled";
      // 공유 창을 띄울 수 없으면 내려받기로 넘어간다
    }
  }
  downloadImage(blob, fileName);
  return "downloaded";
}

/** 이미지를 기기에 내려받는다 */
export function downloadImage(blob: Blob, fileName: string): void {
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = fileName;
  document.body.appendChild(link);
  link.click();
  link.remove();
  // 내려받기가 시작된 뒤에 주소를 풀어 준다
  setTimeout(() => URL.revokeObjectURL(url), 1_000);
}
