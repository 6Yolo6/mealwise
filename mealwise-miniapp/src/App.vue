<script lang="ts">
export default {}
</script>

<style>
page {
  background: #f6f7f2;
  color: #1a3026;
  font-family: -apple-system, BlinkMacSystemFont, 'PingFang SC', 'Microsoft YaHei', sans-serif;
  font-size: 28rpx;
  line-height: 1.5;
  -webkit-font-smoothing: antialiased;
}
view, button, navigator, input, scroll-view, text, textarea, image { box-sizing: border-box; }
button, page button {
  padding: 0;
  margin: 0;
  background: transparent;
  color: inherit;
  font-size: inherit;
  line-height: 1.5;
  border-radius: 0;
}
button::after, page button::after { border: none; pointer-events: none; }
button[disabled] { opacity: .56; }
button.button-hover, .navigator-hover { opacity: .74; }
input { font-size: 28rpx; height: 68rpx; }
.screen { max-width: 620px; margin: 0 auto; padding: 24rpx 32rpx calc(48rpx + env(safe-area-inset-bottom)); }
.has-dock { padding-bottom: calc(184rpx + env(safe-area-inset-bottom)); }
.row, .between, .actions, .btn, .badge, .search, .check { display: flex; align-items: center; }
.between { justify-content: space-between; gap: 16rpx; }
.flex { flex: 1; min-width: 0; }
.title { display: block; font-size: 46rpx; line-height: 1.3; font-weight: 700; letter-spacing: -1rpx; color: #172e24; }
.heading { font-size: 32rpx; font-weight: 650; color: #172e24; line-height: 1.4; }
.caption { color: #5e7066; font-size: 25rpx; }
.link { color: #165b43; font-size: 26rpx; font-weight: 600; }
.ellipsis { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.card {
  background: #fff;
  border-radius: 30rpx;
  border: 1px solid #e5eae2;
  padding: 28rpx;
  box-shadow: 0 4rpx 14rpx rgba(28, 57, 41, .035);
}
.stack > .card + .card { margin-top: 18rpx; }
.actions { gap: 20rpx; }
.actions .btn { flex: 1; }
.btn { justify-content: center; gap: 10rpx; border-radius: 22rpx; font-size: 29rpx; font-weight: 600; min-height: max(44px, 92rpx); padding: 0 22rpx; transition: opacity .15s ease; }
.primary, .primary[disabled] { color: #fff; background: #165b43; }
.secondary { background: #e5f0e8; color: #165b43; }
.danger { color: #b44130; background: #ffefea; }
.small { min-height: max(36px, 72rpx); border-radius: 18rpx; font-size: 26rpx; }
.badge { display: inline-flex; padding: 5rpx 14rpx; font-size: 22rpx; font-weight: 600; color: #1a6648; background: #e9f5e8; border-radius: 12rpx; }
.badge.warn { background: #fff2d8; color: #a8560b; }
.badge.expired { background: #ffece6; color: #bc3d2c; }
.badge.muted { color: #5f7166; background: #eff2ed; }
.dock { position: fixed; z-index: 5; bottom: var(--window-bottom, 0px); left: 0; right: 0; padding: 18rpx 32rpx calc(18rpx + env(safe-area-inset-bottom)); background: rgba(255, 255, 255, 0.96); backdrop-filter: blur(12px); border-top: 1px solid #e5ebe2; }
.dock .actions { max-width: 560px; margin: auto; }
.search { background: #fff; border-radius: 24rpx; padding: 0 24rpx; border: 1px solid #e2e8de; gap: 14rpx; box-shadow: 0 4rpx 14rpx rgba(20, 90, 67, 0.035); }
.search input { flex: 1; min-width: 0; height: 86rpx; }
.check { flex-shrink: 0; justify-content: center; height: 42rpx; width: 42rpx; border-radius: 50%; border: 1.5px solid #98ad9f; }
.check.active { border-color: #145a43; background: #145a43; }
.empty { text-align: center; padding: 74rpx 22rpx; }
.empty .caption { display: block; margin: 12rpx 0 30rpx; }
.empty .btn { display: inline-flex; padding: 0 38rpx; }
.basket { display: block; margin: 0 auto 32rpx; width: 260rpx; height: 192rpx; }
.food-image { width: 88rpx; height: 88rpx; border-radius: 24rpx; background: #f4f6eb; display: flex; align-items: center; justify-content: center; margin-right: 22rpx; }
.food-image image { width: 66rpx; height: 66rpx; }
.pills { white-space: nowrap; }
.pill { display: inline-block; margin-right: 14rpx; padding: 13rpx 26rpx; border-radius: 40rpx; font-size: 26rpx; color: #4d6054; background: #ecefe6; font-weight: 500; }
.pill.active { background: #165b43; color: #fff; font-weight: 600; }
@media (min-width: 640px) {
  .screen { padding-top: 32px; }
}
</style>
