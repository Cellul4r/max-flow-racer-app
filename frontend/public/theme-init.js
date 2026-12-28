try {
  if (localStorage.getItem('mfr-theme') === 'dark') {
    document.documentElement.classList.add('dark')
  }
} catch {
  // Ignore storage access errors in restricted browser contexts.
}
