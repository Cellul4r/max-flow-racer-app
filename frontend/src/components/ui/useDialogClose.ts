import { useState } from 'react'

/**
 * For a dialog its parent mounts only while it is needed. Unmounting at once would skip the close
 * animation, so the dialog closes itself first and calls `onClosed` once it has left the screen.
 *
 * `<Dialog open={open} onOpenChange={...close()}>` with `onCloseAutoFocus` on its content.
 */
export function useDialogClose(onClosed: () => void) {
  const [open, setOpen] = useState(true)
  return {
    open,
    close: () => setOpen(false),
    onCloseAutoFocus: () => {
      // Strict Mode's rehearsal unmount also gets here, while the dialog is still open.
      if (!open) onClosed()
    },
  }
}
