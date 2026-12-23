import { network } from '../src/features/playground/network'

function find(from: string, to: string) {
  const id = (label: string) => network.nodes.find(node => node.label === label)?.id
  return network.edges.find(edge => edge.from === id(from) && edge.to === id(to))
}

/** The ID of the residual edge written 'A->B': it is the backward edge when the network's own edge goes from B to A. */
export function edgeId(name: string): string {
  const [from, to] = name.split('->')
  const forward = find(from, to)
  const edge = forward ?? find(to, from)
  if (!edge) throw new Error(`The network has no edge between ${from} and ${to}`)
  return `${edge.id}:${forward ? 'FORWARD' : 'BACKWARD'}`
}

/** The test ID of a capacity in the residual network. */
export function residual(name: string): string {
  return `residual-${edgeId(name)}`
}

/** The test ID of a capacity in the original network. */
export function original(name: string): string {
  return `edge-${edgeId(name).split(':')[0]}`
}

/** Which node each residual edge points to, by the edge's ID. */
export const targets: Record<string, string> = Object.fromEntries(network.edges.flatMap(({ from, to }) => {
  const [start, end] = [from, to].map(id => network.nodes.find(node => node.id === id)!.label)
  return [[edgeId(`${start}->${end}`), end], [edgeId(`${end}->${start}`), start]]
}))
