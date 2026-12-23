export function moveItemByDelta<T>(items: T[], index: number, delta: -1 | 1): T[] {
  const target = index + delta;
  if (index < 0 || index >= items.length || target < 0 || target >= items.length) {
    return items;
  }
  const next = items.slice();
  const [moved] = next.splice(index, 1);
  next.splice(target, 0, moved);
  return next;
}

export function reorderWithinPinnedGroup<T extends { id: string; pinned: boolean }>(
  entries: T[],
  entryId: string,
  delta: -1 | 1,
): { next: T[]; groupIds: string[]; pinned: boolean } | null {
  const target = entries.find((e) => e.id === entryId);
  if (!target) return null;

  const pinnedItems = entries.filter((e) => e.pinned);
  const unpinnedItems = entries.filter((e) => !e.pinned);
  const group = target.pinned ? pinnedItems : unpinnedItems;
  const idx = group.findIndex((e) => e.id === entryId);
  const nextIdx = idx + delta;
  if (idx < 0 || nextIdx < 0 || nextIdx >= group.length) return null;

  const reorderedGroup = moveItemByDelta(group, idx, delta);
  const next = target.pinned
    ? [...reorderedGroup, ...unpinnedItems]
    : [...pinnedItems, ...reorderedGroup];
  return {
    next,
    groupIds: reorderedGroup.map((e) => e.id),
    pinned: target.pinned,
  };
}
