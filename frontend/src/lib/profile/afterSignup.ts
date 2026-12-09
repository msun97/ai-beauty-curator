import "client-only";

import { toast } from "@/lib/toast";

import { ONBOARDING_PATH } from "./paths";
import { clearPendingProfile, readPendingProfile } from "./pendingProfile";
import { savePendingProfile } from "./pendingProfileSave";
import { profileApi } from "./profileApi";

/**
 * 가입 직후 부른다 (이메일 가입·소셜 가입 공통, FR-PRF-05).
 * 비회원 때 입력해 보관한 피부 프로필이 있으면 회원 프로필로 저장하고, 가입 후 갈 주소를 돌려준다.
 * 저장에 실패하면 온보딩으로 보내 보관한 값으로 다시 저장하게 한다 (가입 자체는 이미 끝났다).
 */
export async function savePendingProfileAfterSignup(nextPath: string): Promise<string> {
  const result = await savePendingProfile({ read: readPendingProfile, clear: clearPendingProfile }, profileApi);
  switch (result.status) {
    case "none":
      return nextPath;
    case "saved":
      if (result.failedAvoided.length > 0) {
        toast.error(
          `기피 성분 ${result.failedAvoided.map((i) => i.name).join(", ")}을(를) 등록하지 못했어요. 마이에서 다시 추가해 주세요.`,
        );
      } else {
        toast.success("입력하신 피부 프로필도 저장했어요.");
      }
      return nextPath;
    case "failed":
      toast.error("가입은 완료됐지만 피부 프로필을 저장하지 못했어요. 입력하신 내용으로 다시 저장해 주세요.");
      return `${ONBOARDING_PATH}?next=${encodeURIComponent(nextPath)}`;
  }
}
