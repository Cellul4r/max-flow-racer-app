import { render } from '@testing-library/react'
import { expect, it } from 'vitest'
import { WrongAnswers } from './WrongAnswers'

it.each([
  [0, true, ''],
  [1, true, 'Incorrect final submissions: 1 (−50 pts)'],
  [5, true, 'Incorrect final submissions: 5 (−250 pts)'],
  [7, true, 'Incorrect final submissions: 7 (−250 pts)'],
  [3, false, 'Incorrect final submissions: 3'],
])('after %i wrong answers, with penalties %s, it says "%s"', (count, costPoints, text) => {
  const { container } = render(<WrongAnswers count={count} costPoints={costPoints} />)
  expect(container.textContent).toBe(text)
})
