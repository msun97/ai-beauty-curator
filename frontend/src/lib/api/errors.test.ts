import { describe, expect, it } from "vitest";

import { ApiError, GENERIC_ERROR_MESSAGE, describeError, networkError, userFacingTraceId } from "./errors";

describe("describeError", () => {
  it("ApiError는 백엔드 문구를 그대로 쓰고, 4xx면 오류 코드를 숨긴다 (FIX-007)", () => {
    const error = new ApiError({ status: 400, code: "INVALID_INPUT", message: "입력값을 확인해 주세요.", traceId: "a1b2c3d4e5f60718" });
    expect(describeError(error)).toEqual({ message: "입력값을 확인해 주세요.", traceId: null });
  });

  it("서버 오류(5xx) ApiError는 문의용 오류 코드를 보여준다", () => {
    const error = new ApiError({ status: 500, code: "INTERNAL_ERROR", message: "일시적인 문제가 생겼어요.", traceId: "a1b2c3d4e5f60718" });
    expect(describeError(error)).toEqual({ message: "일시적인 문제가 생겼어요.", traceId: "a1b2c3d4e5f60718" });
  });

  it("서버 컴포넌트 오류는 기본 문구와 digest를 쓴다", () => {
    const error = Object.assign(new Error("DB password wrong"), { digest: "1234567890" });
    expect(describeError(error)).toEqual({ message: GENERIC_ERROR_MESSAGE, traceId: "1234567890" });
  });

  it("Error가 아닌 값이 throw 되어도 기본 문구를 쓴다", () => {
    expect(describeError("boom")).toEqual({ message: GENERIC_ERROR_MESSAGE, traceId: null });
    expect(describeError(null)).toEqual({ message: GENERIC_ERROR_MESSAGE, traceId: null });
  });
});

describe("userFacingTraceId (FIX-007)", () => {
  const withStatus = (status: number) => new ApiError({ status, code: "X", message: "m", traceId: "trace-1" });

  it("사용자 실수(4xx)는 오류 코드를 숨긴다: 입력 오류, 로그인 실패·만료, 권한, 없음, 충돌, 요청 너무 많음", () => {
    for (const status of [400, 401, 403, 404, 409, 429]) {
      expect(userFacingTraceId(withStatus(status)), String(status)).toBeNull();
    }
  });

  it("서버 오류(5xx)는 문의용 오류 코드를 보여준다", () => {
    for (const status of [500, 502, 503, 504]) {
      expect(userFacingTraceId(withStatus(status)), String(status)).toBe("trace-1");
    }
  });

  it("연결 실패(status 0)는 받은 오류 코드가 있으면 보여준다 (응답을 못 받았으니 보통은 없음)", () => {
    expect(userFacingTraceId(new ApiError({ status: 0, code: "NETWORK_ERROR", message: "m", traceId: "t" }))).toBe("t");
    expect(describeError(networkError())).toEqual({
      message: "연결이 원활하지 않아요. 잠시 후 다시 시도해 주세요.",
      traceId: null,
    });
  });

  it("화면에서만 숨길 뿐 ApiError에는 추적 ID가 그대로 남는다 (로그·디버깅용)", () => {
    const error = withStatus(400);
    expect(describeError(error).traceId).toBeNull();
    expect(error.traceId).toBe("trace-1");
  });
});
