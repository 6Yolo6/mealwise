# Mealwise 与 Cloudflare Tunnel 同机部署

当前笔记本用于开发和测试。正式部署时，将 Mealwise 源码或发布产物、MySQL、Redis、MinIO、模型文件和本地识别服务放到已经运行 cloudflared 的那台笔记本。

请求路径为微信客户端 → Cloudflare HTTPS 域名 → 部署笔记本的 Tunnel → 同机 127.0.0.1:8081 后端。

## 部署机准备

以下命令按 Windows 部署机编写。部署机需要 JDK 21、Docker、Python 3.10–3.12。若在部署机从源码构建，还需要 Maven 3.9+ 和 Node.js 20+。

复制项目时需要同时带上模型文件，模型目录位于被 Git 忽略的 .local 下。

- 后端发布产物为 mealwise-server/mealwise-app/target/mealwise-app-0.1.0-SNAPSHOT.jar。
- MySQL、Redis、MinIO 使用 compose.yaml 启动，数据库初始化与词典升级由 Flyway 执行。
- 手机模型需要 .local/device-model/food-vision.onnx、manifest.json 和 LICENSE.txt。
- 本地视觉服务需要 tools/local_vision.py、tools/vision_foods.py、.local/clip.onnx 和 .local/tokenizer.json。
- 管理端使用 mealwise-admin/dist 的发布构建，由静态站点服务托管并将 /api/v1 代理到后端。
- 微信发布包位于 mealwise-miniapp/dist/build/mp-weixin，通过微信开发者工具上传。

在部署机安装本地识别依赖，并启动基础设施。

```powershell
python -m pip install --target .local/vision -r tools/requirements-vision.txt
docker compose up -d mysql redis minio
```

当前开发环境使用本地构建的 lumbox/minio 镜像。若部署机使用同一镜像，需要先导入镜像并设置 MINIO_IMAGE。具体导入与数据库数据迁移在部署时按实际环境执行。需要保留已有库存时，同步迁移 MySQL 数据和 MinIO 对象数据。

## Mealwise 后端

正式公网接入使用 prod Profile，按实际数据库和对象存储配置设置 DB_PASSWORD、MINIO_ACCESS_KEY、MINIO_SECRET_KEY，并设置至少 32 字节的随机 JWT_SECRET、WX_APP_ID、WX_APP_SECRET 和 MEALWISE_ADMIN_IDS。密钥通过环境变量注入，Compose 与后端使用一致的数据库和对象存储凭据。

将 JAVA_HOME 设置为部署机的 JDK 21 目录，从项目根目录启动生产后端。

```powershell
& "$env:JAVA_HOME/bin/java.exe" -jar mealwise-server/mealwise-app/target/mealwise-app-0.1.0-SNAPSHOT.jar --spring.profiles.active=prod,local-vision --server.address=127.0.0.1 --server.port=8081
```

在另一个终端从项目根目录启动本地视觉服务。

```powershell
$env:PYTHONPATH = (Join-Path (Get-Location) '.local/vision')
python -B tools/local_vision.py
```

后端监听 127.0.0.1:8081，本地识别服务监听 127.0.0.1:19020。MySQL、Redis 和 MinIO 使用同机本地地址。8080 留给现有项目。

## 已有 Tunnel 的路由

在部署笔记本对应的 Cloudflare Tunnel 中，新增一个固定的公网主机名，服务类型选择 HTTP，源站设置为 http://127.0.0.1:8081。将 Mealwise 路由合并到已有 Tunnel 的配置中。

若 Tunnel 使用本地 YAML 配置，以下片段需要合并到已有 ingress 列表。替换公网主机名，并保持最终兜底规则位于列表最后。

```yaml
ingress:
  - hostname: mealwise.example.com
    service: http://127.0.0.1:8081
  - service: http_status:404
```

公网 HTTPS 在 Cloudflare 提供，连接器到 Mealwise 使用同机 HTTP。若路由启用了 Cloudflare Access，需要确保微信 API 请求能够直接返回 JSON 或模型文件。登录跳转页面会影响微信调用。

公网通路的检查地址如下。

- GET https://mealwise.example.com/api/v1/inventory 应在未登录时返回 401。
- POST https://mealwise.example.com/api/v1/auth/dev-login 在 prod 下应被拒绝。
- GET https://mealwise.example.com/api/v1/media/device-model/manifest 应返回模型信息及 licenseNotice。
- GET https://mealwise.example.com/api/v1/media/device-model/food-vision.onnx 应返回模型文件，大小与 manifest 一致。

## 微信发布构建

在 mealwise-miniapp 目录设置实际域名后构建。

```powershell
$env:VITE_MP_API_BASE_URL = 'https://mealwise.example.com/api/v1'
npm run build:mp-weixin
```

微信平台分别配置同一 HTTPS 主机名的 request、uploadFile 和 downloadFile 合法域名。合法域名填写主机名，不附带 /api/v1 路径。域名还需要满足微信平台当时的校验要求。

部署笔记本、Mealwise 服务和 Tunnel 进程需要保持运行并联网。部署机进入睡眠会中断公网服务。

## 模型许可

已核对 ONNX 模型卡的 license 为 mit，并取得 TinyCLIP 官方许可和 CLIP 许可正文。源码中保存在 mealwise-server/mealwise-app/src/main/resources/licenses/tinyclip.txt。导出脚本将同一正文写入 .local/device-model/LICENSE.txt 和 manifest.json 的 licenseNotice 字段。微信客户端下载后，将许可正文与模型一起存入本地文件系统。

MIT 许可文本授予使用、修改和分发权限，并要求保留版权与许可声明。

官方来源

- https://huggingface.co/onnx-community/TinyCLIP-ViT-8M-16-Text-3M-YFCC15M-ONNX/blob/main/README.md
- https://github.com/microsoft/Cream/blob/main/TinyCLIP/LICENSE
- https://github.com/openai/CLIP/blob/main/LICENSE
