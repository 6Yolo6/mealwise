import { createApp } from 'vue'
import { createPinia } from 'pinia'
import {
  ElAlert, ElButton, ElCheckbox, ElDialog, ElForm, ElIcon, ElInput, ElInputNumber,
  ElInputTag, ElLoading, ElMessage, ElMessageBox, ElPagination, ElSelect,
} from 'element-plus/es/components/index'
import { makeInstaller } from 'element-plus/es/make-installer'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import App from './App.vue'
import router from './router'
import './styles.css'

const app = createApp(App)
const controls = makeInstaller([
  ElAlert, ElButton, ElCheckbox, ElDialog, ElForm, ElIcon, ElInput, ElInputNumber,
  ElInputTag, ElLoading, ElMessage, ElMessageBox, ElPagination, ElSelect,
])
app.use(createPinia())
app.use(router)
app.use(controls, { locale: zhCn })
app.mount('#app')
