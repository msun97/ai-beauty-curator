import { describe, expect, it } from "vitest";

import { ApiError, GENERIC_ERROR_MESSAGE, describeError } from "./errors";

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
