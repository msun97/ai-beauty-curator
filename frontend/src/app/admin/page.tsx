import { redirect } from "next/navigation";

import { ADMIN_PRODUCTS_PATH } from "@/lib/admin/paths";

export default function AdminHome() {
  redirect(ADMIN_PRODUCTS_PATH);
}
