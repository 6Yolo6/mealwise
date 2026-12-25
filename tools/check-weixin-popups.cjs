const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')

const output = path.resolve(__dirname, '../mealwise-miniapp/dist/dev/mp-weixin')

function parseElements(source) {
  const elements = []
  const stack = []
  for (const match of source.matchAll(/<(\/?)([\w:-]+)([^>]*?)(\/?)>/g)) {
    if (match[1]) {
      assert.equal(stack.pop()?.tag, match[2])
      continue
    }
    const attributes = Object.fromEntries([...match[3].matchAll(/([\w:-]+)="([^"]*)"/g)].map(attribute => [attribute[1], attribute[2]]))
    const element = { tag: match[2], attributes, parent: stack.at(-1) }
    elements.push(element)
    if (!match[4]) stack.push(element)
  }
  assert.equal(stack.length, 0)
  return elements
}

function hasClass(element, className) {
  return (element.attributes.class || '').split(/[\s'"]/).includes(className)
}

function binding(value) {
  const match = value?.match(/^{{([\w.]+)}}$/)
  assert.ok(match, `Unsupported binding: ${value}`)
  return match[1]
}

const popups = [
  ['components/VoiceEntrySheet', 'mask', 'sheet'],
  ['components/FoodPicker', 'overlay', 'sheet'],
  ['components/PurchaseSheet', 'shade', 'panel'],
  ['pages/leftover/list', 'overlay', 'sheet'],
  ['pages/recipe/cooking', 'overlay', 'sheet'],
  ['pages/plan/week', 'overlay', 'sheet'],
]

for (const [file, rootClass, panelClass] of popups) {
  const elements = parseElements(readFileSync(path.join(output, `${file}.wxml`), 'utf8'))
  const root = elements.find(element => hasClass(element, rootClass))
  const backdrop = elements.find(element => hasClass(element, 'backdrop'))
  const panel = elements.find(element => hasClass(element, panelClass))
  assert.ok(root && backdrop && panel, `${file}: missing popup elements`)
  assert.equal(root.attributes.bindtap, undefined, `${file}: popup root must not dismiss bubbled input taps`)
  assert.equal(backdrop.parent, root, `${file}: backdrop must be separate from the panel`)
  assert.equal(panel.parent, root, `${file}: panel must be a sibling of the backdrop`)
  assert.ok(backdrop.attributes.bindtap, `${file}: backdrop must still dismiss`)
  assert.ok(panel.attributes.catchtap, `${file}: panel must catch native taps`)
  console.log(`PASS WeChat event structure: ${file}`)
}

async function checkVoiceInteractions() {
  const events = []
  const requests = []
  const navigations = []
  const store = {}
  let resolveParse
  let rejectParse
  let component
  const vendor = {
    defineComponent: value => value,
    ref: value => ({ value }),
    onUnmounted() {},
    e: Object.assign,
    p: value => value,
    o: handler => handler,
    f: (items, callback) => items.map(callback),
    t: String,
    unref: value => value,
    _export_sfc: value => value,
    index: { hideKeyboard() {}, navigateTo: options => navigations.push(options.url) },
  }
  const dependencies = {
    '../common/vendor.js': vendor,
    '../api/recognition.js': {
      parseVoiceInventory(text) {
        requests.push(text)
        return new Promise((resolve, reject) => { resolveParse = resolve; rejectParse = reject })
      },
    },
    '../store/inventory.js': { useInventoryStore: () => store },
    '../utils/request.js': { wechatClient: true, notify: error => events.push(['error', error.message]) },
  }
  vm.runInNewContext(readFileSync(path.join(output, 'components/VoiceEntrySheet.js'), 'utf8'), {
    require(name) { assert.ok(name in dependencies, `Unexpected import: ${name}`); return dependencies[name] },
    wx: { createComponent: value => { component = value } },
  })
  const render = component.setup({}, { emit: (...args) => events.push(args) })
  const elements = parseElements(readFileSync(path.join(output, 'components/VoiceEntrySheet.wxml'), 'utf8'))
  const textarea = elements.find(element => element.tag === 'textarea')
  const backdrop = elements.find(element => hasClass(element, 'backdrop'))
  const closeButton = elements.find(element => hasClass(element, 'close-btn'))
  const sampleButton = elements.find(element => hasClass(element, 'sample-chip'))
  const submitButton = elements.find(element => hasClass(element, 'submit-btn'))
  const root = elements.find(element => hasClass(element, 'mask'))
  const state = () => render({}, [])
  const dispatch = (element, attribute, detail) => state()[binding(element.attributes[attribute])]({ detail })
  const tap = target => {
    for (let element = target; element; element = element.parent) {
      const handler = element.attributes.catchtap || element.attributes.bindtap
      if (handler) state()[binding(handler)]({ target: { id: 'input' }, currentTarget: { id: 'popup' } })
      if (element.attributes.catchtap) break
    }
  }

  assert.equal(textarea.attributes['adjust-position'], '{{false}}')
  tap(textarea)
  assert.deepEqual(events, [])
  dispatch(textarea, 'bindfocus', { height: 300 })
  dispatch(textarea, 'bindkeyboardheightchange', { height: 320 })
  const bottomKey = root.attributes.style.match(/\+\s*(\w+)}}/)[1]
  assert.equal(state()[bottomKey], '320px')
  dispatch(textarea, 'bindinput', { value: '加了两个鸡蛋和三个西红柿' })
  assert.equal(state()[binding(textarea.attributes.value)], '加了两个鸡蛋和三个西红柿')
  dispatch(textarea, 'bindkeyboardheightchange', { height: 0 })
  assert.equal(state()[bottomKey], 'var(--window-bottom, 0px)')
  const sampleHandler = binding(sampleButton.attributes.bindtap).split('.').at(-1)
  state()[binding(sampleButton.attributes['wx:for'])][0][sampleHandler]()
  assert.deepEqual(events, [])
  assert.equal(state()[binding(submitButton.attributes.disabled)], false)
  const expectedText = state()[binding(textarea.attributes.value)]
  const submission = dispatch(submitButton, 'bindtap', {})
  const duplicate = dispatch(submitButton, 'bindtap', {})
  tap(backdrop)
  tap(closeButton)
  assert.deepEqual(events, [])
  assert.deepEqual(requests, [expectedText])
  assert.equal(state()[binding(submitButton.attributes.disabled)], true)
  const recognition = { logId: 17, candidates: [{ name: '鸡蛋' }, { name: '西红柿' }] }
  resolveParse(recognition)
  await Promise.all([submission, duplicate])
  assert.equal(store.recognition, recognition)
  assert.deepEqual(events, [['close']])
  assert.deepEqual(navigations, ['/pages/inventory/confirm'])
  events.length = 0
  const failingSubmission = dispatch(submitButton, 'bindtap', {})
  rejectParse(new Error('识别服务暂不可用'))
  await failingSubmission
  assert.deepEqual(events, [['error', '识别服务暂不可用']])
  assert.equal(state()[binding(textarea.attributes.value)], expectedText)
  assert.equal(state()[binding(submitButton.attributes.disabled)], false)
  events.length = 0
  tap(backdrop)
  assert.deepEqual(events, [['close']])
  events.length = 0
  tap(closeButton)
  assert.deepEqual(events, [['close']])
  console.log('PASS compiled voice handlers: tap, keyboard height, text, sample, duplicate prevention, busy close, success, retry, dismissal')
  console.log('Scope: compiled WXML/JS with mocked uni APIs; native device keyboard still requires device validation.')
}

checkVoiceInteractions().catch(error => { console.error(error); process.exitCode = 1 })
