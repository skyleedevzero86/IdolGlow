import { userStore } from "./adminOpsData";

export function withdrawnAuthorIds(): ReadonlySet<number> {
  return new Set(
    userStore
      .read()
      .filter((user) => user.accountStatus === "WITHDRAWN")
      .map((user) => user.id),
  );
}

export function isWithdrawnAuthor(userId: number): boolean {
  return withdrawnAuthorIds().has(userId);
}
