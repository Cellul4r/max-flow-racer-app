import { expect } from '@playwright/test'
import type { Locator, Page } from '@playwright/test'

/** Switches the root theme class, as the future theme switch will. */
export async function theme(page: Page, dark: boolean) {
  await page.evaluate(value => document.documentElement.classList.toggle('dark', value), dark)
  await expect(page.locator('html')).toHaveCSS('color-scheme', dark ? 'dark' : 'light')
  // Buttons fade to their new colors. Halfway, nothing on them can be read.
  await page.evaluate(() => Promise.allSettled(document.getAnimations().filter(each => each instanceof CSSTransition).map(each => each.finished)))
}

export async function tokenColor(page: Page, name: string) {
  return page.evaluate(token => {
    const hex = getComputedStyle(document.documentElement).getPropertyValue(token).trim()
    return `rgb(${[1, 3, 5].map(index => parseInt(hex.slice(index, index + 2), 16)).join(', ')})`
  }, name)
}

// Audit rendered colors, not duplicated hex constants. Backgrounds can come from
// ancestor surfaces; functional text, strokes and focus indicators have different targets.
export async function contrastFailures(locator: Locator, property = 'color', minimum = 4.5) {
  return locator.evaluateAll((elements, options) => {
    function channels(color: string) {
      return (color.match(/[\d.]+/g) ?? []).map(Number)
    }
    function luminance(color: string) {
      const linear = channels(color).slice(0, 3).map(value => {
        const channel = value / 255
        return channel <= .04045 ? channel / 12.92 : ((channel + .055) / 1.055) ** 2.4
      })
      return linear[0] * .2126 + linear[1] * .7152 + linear[2] * .0722
    }
    return elements.flatMap(element => {
      let surface: Element | null = element
      let background = 'rgba(0, 0, 0, 0)'
      while (surface) {
        background = getComputedStyle(surface).backgroundColor
        const values = channels(background)
        if (values.length === 3 || values[3] === 1) break
        surface = surface.parentElement
      }
      const foreground = getComputedStyle(element).getPropertyValue(options.property)
      const [low, high] = [luminance(foreground), luminance(background)].sort((a, b) => a - b)
      const ratio = (high + .05) / (low + .05)
      return ratio >= options.minimum ? [] : [{
        element: element.getAttribute('data-testid') ?? element.className.toString(),
        foreground, background, ratio,
      }]
    })
  }, { property, minimum })
}
