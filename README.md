# Mealwise

家庭智能备餐与冰箱食材管理平台（已完成 P0–P2 全阶段核心能力）：涵盖 AI 拍照识别与语音快速入库、库存看板与临期提醒、规则式菜谱推荐与烹饪自动扣减、剩菜追踪、周计划、多采购清单与超市直通降级、多人家庭共享冰箱、近 7 天营养统计与中文饮食周报 PDF 导出，以及 uni-app 小程序（H5 / 微信小程序）和 Vue 3 Web 管理端。

## 环境

- JDK 21、Maven 3.9+、Node.js 20+、Docker Compose。
- 可选的本地视觉识别需要 Python 3.10–3.12；首次启动会从 Hugging Face 下载约 24 MB 模型到被 Git 忽略的 `.local/` 目录。
- **端口约定（严禁占用 `8080`）**：
  - 后端 Spring Boot：`8081`（可通过 `SERVER_PORT` 覆盖）
  - 小程序 H5（`mealwise-miniapp`）：`5178`（`strictPort: true`，代理 `/api/v1` 至 `127.0.0.1:8081`）
  - Web 管理端（`mealwise-admin`）：`5179`（`strictPort: true`，代理 `/api/v1` 至 `127.0.0.1:8081`）
  - 基础设施：MySQL `13316`、Redis `16386`、MinIO S3 API `19010`、MinIO Console `19011`、本地视觉服务 `19020`

## 本地开发

已经初始化本地依赖后，可在根目录运行 `.\mealwise.bat server` 恢复已有的 MySQL、Redis、MinIO 容器并启动开发后端和本地视觉服务。`.\mealwise.bat dev` 会先检查并启动这些服务，再连接 USB 手机并启动微信开发编译。后端固定监听 `127.0.0.1:8081`，启动日志位于 `.local/logs/`。

1. 启动 MySQL、Redis 和 MinIO：

   ```powershell
   docker compose up -d mysql redis minio
   ```

   `compose.yaml` 保留 `MINIO_IMAGE` 覆盖项。Docker Hub 当前无法确认所列默认 MinIO 标签可拉取；如果新机器上不能拉取该镜像，请将 `MINIO_IMAGE` 设置为该环境可拉取的 MinIO 镜像。Compose 的 `.env` 只用于 Compose 插值，Spring 不会自动读取它；若调整数据库或 MinIO 凭据，还要将同名变量导出到启动 Spring 的 shell。

2. 在一个终端启动本地视觉服务并等待 `TinyCLIP ... ready`：

   ```powershell
   python -m pip install --target .local/vision -r tools/requirements-vision.txt
   $env:PYTHONPATH = '.local/vision'
   python -B tools/local_vision.py
   ```

   模型第一次运行需访问 `huggingface.co`。此调试适配器用于识别照片中最可能的一种食材，不等同于多食材 VLM；需要多食材识别时，配置兼容的云端视觉模型和 `AI_API_KEY`。

3. 在另一个终端启用开发 Profile 并运行后端：

   ```powershell
   mvn -f mealwise-server/pom.xml package
   java -jar mealwise-server/mealwise-app/target/mealwise-app-0.1.0-SNAPSHOT.jar --spring.profiles.active=dev,local-vision
   ```

   不要只启用默认 Profile：默认 `prod` Profile 要求独立的 `JWT_SECRET`。`dev` Profile 提供仅供本机联调用的登录端点；它不是微信登录或生产鉴权。

4. 在第三个终端启动前端：

   ```powershell
   Set-Location mealwise-miniapp
   npm ci
   npm run dev:h5
   ```

   打开 Vite 启动日志给出的本地地址。Vite 固定监听 `127.0.0.1:5178`，并将 `/api/v1` 转发到 `127.0.0.1:8081`；`strictPort` 会在 `5178` 不可用时直接报错，不会静默改用其他端口。后端端口可用 `SERVER_PORT` 覆盖。

   Android 微信真机开发调试：连接 USB 并授权调试后，在仓库根目录运行 `.\mealwise.bat dev`，自动执行 `adb reverse tcp:8081 tcp:8081` 并启动小程序开发态编译。微信开发者工具导入 `mealwise-miniapp/dist/dev/mp-weixin`，确认 AppID 为 `wxfa7a9aa97adde166`，在本地设置中勾选「不校验合法域名、web-view（业务域名）、TLS 版本以及 HTTPS 证书」，然后重新启动真机调试。小程序请求 `http://127.0.0.1:8081/api/v1`，通过 USB 转发到仅监听本机的后端；H5 继续使用 `/api/v1` 代理。

   USB 拔插或手机重连后，重新运行 `.\mealwise.bat android` 恢复转发，`.\mealwise.bat status` 可检查转发是否缺失。开发态请求失败时，控制台会输出实际 URL 和微信返回的 `errMsg`。自定义小程序地址使用 `VITE_MP_API_BASE_URL`；发布或不使用 USB 时，需配置手机可访问的 HTTPS 服务和合法域名。微信端口语入库支持文字解析，可在输入框使用手机键盘的语音输入；页面内麦克风识别目前仅在支持 Web Speech API 的 H5 浏览器中可用。

5. 在第四个终端启动 Web 管理端（P2-04）：

   ```powershell
   Set-Location mealwise-admin
   npm install
   npm run dev
   ```

   打开 `http://127.0.0.1:5179/`。开发模式默认以管理员身份（`MEALWISE_ADMIN_IDS=1`）免密联调，提供数据看板（ECharts 5）、食材词典管理、菜谱管理（含步骤拖拽排序与封面上传）以及脱敏用户管理。

## 食材与手机模型

上游 MIT 许可正文保存在 `mealwise-server/mealwise-app/src/main/resources/licenses/tinyclip.txt`。导出模型时同时生成 `LICENSE.txt` 并将许可写入模型清单，微信客户端下载后将许可与模型一同保存。

食材词典包含 489 项常见食材及别名。手动、语音确认和拍照确认均支持直接填写自定义名称，自定义条目按家庭库存保存。没有词典保质期时可自行填写到期日。拍照结果和识别失败后的手动页面会保留原照片的 224×224 JPEG 缩略图，也可移除照片后保存。

电脑本地视觉使用约 24.28 MB 的 TinyCLIP 量化模型及约 3.64 MB 分词器。微信拍照页提供“下载模型”入口，手机端导出模型约 33.65 MB，包含 168 类候选。模型只在用户点击后下载，并保存在微信本地文件系统，加载前检查大小和摘要。代码根据微信返回的内存和性能等级检查可用性并选择推理精度。原生推理失败时尝试在线识别，低置信度结果进入手动录入。

手机模型由已有权重导出，部署前在仓库根目录执行以下命令，并将 `.local/device-model` 随后端部署。可通过 `mealwise.device-model-directory` 配置模型目录。

```powershell
python -m pip install --target .local/model-tools onnx==1.17.0
python tools/export_device_model.py
```

导出脚本在电脑 ONNX Runtime 中检查模型结构和输出形状。微信原生算子兼容性、手机内存峰值及耗时需要真机验收。正式发布时，设置 `VITE_MP_API_BASE_URL` 指向手机可访问的 HTTPS API，并在微信平台配置对应的 request 和 downloadFile 域名。后端生产环境需要配置微信登录凭据、独立 JWT 密钥及管理员用户 ID，发布前还需验收正式登录、模型下载和订阅消息。

管理端开发模式使用本机开发登录，发布构建通过 `/login` 页面输入后端签发的管理员凭证。后端的 `MEALWISE_ADMIN_IDS` 决定管理员身份。凭证过期后需要重新登录，管理端的 `/api/v1` 请求需要由部署环境代理到后端。

## 验证命令

正式部署时，将 Mealwise 和依赖放到运行 Tunnel 的那台笔记本，源站设置为 `http://127.0.0.1:8081`。详细步骤见 [Tunnel 同机部署](docs/cloudflare-tunnel.md)。

```powershell
$env:JAVA_HOME = '<JDK 21 安装目录>'
mvn -f mealwise-server/pom.xml test
```

MySQL 集成用例默认跳过。先启动本地基础设施后，可设置 `$env:MEALWISE_INTEGRATION = 'true'` 再运行同一命令，启用库存及识别确认集成测试。前端检查命令：

```powershell
cd mealwise-miniapp
npm run type-check
npm run build:h5
npm run build:mp-weixin
```

微信小程序弹窗事件回归：先运行 `.\mealwise.bat mp-dev` 等待编译完成，再运行 `node tools/check-weixin-popups.cjs`。检查编译后的六处 WXML，验证输入点击不会冒泡关闭；同时执行编译后语音组件的输入、键盘高度、示例、提交去重、忙碌关闭保护、解析失败保留文字等用例。此命令使用模拟的 `uni` API，不能代替微信真机键盘验收；真机仍需实际点击首页/库存的输入框、输入文字、解析、修改食材并确认库存更新。

Web 管理端检查命令：

```powershell
cd mealwise-admin
npm run type-check
npm run build
```

## 已完成功能矩阵（P0–P2）

- **P0 核心闭环**：食材照片识别 + 别名归一 + 幂等确认入库（P0-01）、手动/扫码/批量库存管理（P0-02）、分类库存看板与临期高亮（P0-03）、约束式菜谱推荐（P0-04）、烹饪引导/计时与库存临期先出事务扣减（P0-05）、每日 08:00 临期与剩菜定时推送（P0-06）、微信一键登录与开发态联调（P0-07）。
- **P1 进阶体验**：剩菜追踪与推荐提权（P1-01）、多采购清单/按缺料生成/一键入库（P1-02）、家用设备档案与过滤（P1-03）、辣度/忌口/饮食偏好档案（P1-04）、7 天周计划生成与日历（P1-05）、近 7 天热量与三大营养素统计（P1-06）、菜谱结构化步骤与图文详情（P1-07）。
- **P2 增长与管理**：多人家庭共享冰箱与一次性邀请码（P2-01）、可配置超市合作网关与降级复制清单（P2-02）、中文语音/口语快速入库解析（P2-03）、Vue 3 + Element Plus + ECharts 5 Web 管理端（P2-04）、中文饮食与冰箱周报 PDF 导出（P2-05）。
- **真机与外部集成说明**：微信正式登录/订阅消息需配置 `WX_APP_ID`、`WX_APP_SECRET`、`WX_EXPIRE_TEMPLATE_ID`；超市直通需配置合作方网关凭据（未配置时自动降级返回 `MARKET_UNAVAILABLE` 并提供复制清单）；可选 LLM 推荐语可通过 `mealwise.recommend.suggestions-enabled=true` 与 `AI_API_KEY` 开启。
