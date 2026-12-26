/** For a title's `ref`. The button that was pressed is gone with its page, so the keyboard and the screen reader go on from here. */
export function focusTitle(title: HTMLElement | null) {
  title?.focus({ preventScroll: true })
}
