/** 백엔드 ResAuthUserDTO */
export type AuthUser = {
  id: number;
  email: string;
  nickname: string;
  role: "USER" | "ADMIN";
  /** 비밀번호가 있는 계정인지. 없으면(구글 전용, FIX-010) 탈퇴 때 비밀번호 대신 구글로 본인 확인한다 */
  hasPassword: boolean;
};
