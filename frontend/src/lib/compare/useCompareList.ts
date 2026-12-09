"use client";

import { useState, useSyncExternalStore } from "react";

import { addedMessage, COMPARE_FULL_MESSAGE } from "./display";
import { compareListApi } from "./compareListApi";
import type { CompareOwner } from "./types";
import {
  addGuestCompare,
  readGuestCompare,
  removeGuestCompare,
  serverGuestCompare,
  subscribeGuestCompare,
} from "./guestCompare";
import { toast } from "@/lib/toast";

/** 담을 상품 (상품 상세에서) */
export type CompareTarget = { productId: number; categoryCode: string };

/**
 * 비교 목록 (FR-CMP-01). 회원은 계정 목록(서버에서 불러온 값으로 시작)을, 비회원은 브라우저 목록을 쓴다.
 * 담기·빼기 결과는 알림으로 알린다. 회원 목록을 불러오지 못했으면(unavailable) 브라우저에 잘못 담지 않게 막는다.
 */
export function useCompareList(owner: CompareOwner) {
  const guestItems = useSyncExternalStore(subscribeGuestCompare, readGuestCompare, serverGuestCompare);
  const [memberIds, setMemberIds] = useState(() =>
    owner.kind === "member" ? owner.list.items.map((i) => i.product.id) : [],
  );
  const [busy, setBusy] = useState(false);

  const ids = owner.kind === "member" ? memberIds : owner.kind === "guest" ? guestItems.map((i) => i.productId) : [];

  async function add(target: CompareTarget): Promise<void> {
    if (owner.kind === "unavailable") {
      toast.error("비교 목록을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.");
      return;
    }
    if (owner.kind === "guest") {
      const result = addGuestCompare(target);
      if (result.status === "full") toast.info(COMPARE_FULL_MESSAGE);
      else toast.success(addedMessage(result));
      return;
    }
    if (busy) return;
    setBusy(true);
    try {
      const existed = memberIds.includes(target.productId);
      const result = await compareListApi.add(target.productId);
      if (result.status === "full") {
        toast.info(result.message);
        return;
      }
      const nextIds = result.list.items.map((i) => i.product.id);
      setMemberIds(nextIds);
      toast.success(
        addedMessage({
          status: existed ? "exists" : "added",
          count: nextIds.length,
          mixedCategory: result.list.mixedCategory,
        }),
      );
    } catch (e) {
      toast.error(e);
    } finally {
      setBusy(false);
    }
  }

  /** 뺀다. 실패하면 알리고 false */
  async function remove(productIds: number[]): Promise<boolean> {
    if (owner.kind === "guest") {
      removeGuestCompare(productIds);
      return true;
    }
    if (owner.kind === "unavailable") return false;
    try {
      await Promise.all(productIds.map((id) => compareListApi.remove(id)));
      setMemberIds((prev) => prev.filter((id) => !productIds.includes(id)));
      return true;
    } catch (e) {
      toast.error(e);
      return false;
    }
  }

  return { ids, busy, add, remove };
}
