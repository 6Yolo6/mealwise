<script lang="ts">
export default {}
</script>

<style>
page {
  background: #f8f9f4;
  color: #182f26;
  font-family: -apple-system, BlinkMacSystemFont, 'PingFang SC', 'Microsoft YaHei', sans-serif;
  font-size: 28rpx;
  line-height: 1.5;
  -webkit-font-smoothing: antialiased;
}
view, button, input, scroll-view, text, textarea { box-sizing: border-box; }
button, uni-button {
  padding: 0;
  margin: 0;
  background: transparent;
  color: inherit;
  font-size: inherit;
  line-height: 1.5;
  border-radius: 0;
}
button::after, uni-button::after { border: none; pointer-events: none; }
button[disabled] { opacity: .55; }
button.button-hover { opacity: .75; }
input { font-size: 28rpx; height: 68rpx; }
.screen { max-width: 620px; margin: 0 auto; padding: 24rpx 32rpx calc(56rpx + env(safe-area-inset-bottom)); }
.has-dock { padding-bottom: calc(184rpx + env(safe-area-inset-bottom)); }
.row, .between, .actions, .btn, .badge, .search, .check { display: flex; align-items: center; }
.between { justify-content: space-between; gap: 16rpx; }
.flex { flex: 1; min-width: 0; }
.title { display: block; font-size: 44rpx; line-height: 1.3; font-weight: 700; letter-spacing: -1rpx; color: #182f26; }
.heading { font-size: 32rpx; font-weight: 650; color: #182f26; }
.caption { color: #66786d; font-size: 24rpx; }
.link { color: #145a43; font-size: 26rpx; font-weight: 600; }
.ellipsis { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.card {
  background: #fff;
  border-radius: 28rpx;
  border: 1px solid #e6ece3;
  padding: 28rpx;
  box-shadow: 0 6rpx 24rpx rgba(20, 90, 67, 0.045);
}
.stack > .card + .card { margin-top: 18rpx; }
.actions { gap: 20rpx; }
.actions .btn { flex: 1; }
.btn { justify-content: center; gap: 10rpx; border-radius: 22rpx; font-size: 29rpx; font-weight: 600; min-height: 92rpx; padding: 0 22rpx; transition: opacity .15s ease, transform .15s ease; }
.primary, .primary[disabled] { color: #fff; background: linear-gradient(135deg, #145a43 0%, #1d7356 100%); box-shadow: 0 8rpx 20rpx rgba(20, 90, 67, 0.2); }
.secondary { background: #e6f0e8; color: #145a43; }
.danger { color: #b44130; background: #ffefea; }
.small { min-height: 68rpx; border-radius: 18rpx; font-size: 25rpx; }
.badge { display: inline-flex; padding: 5rpx 14rpx; font-size: 22rpx; font-weight: 600; color: #1a6648; background: #e9f5e8; border-radius: 12rpx; }
.badge.warn { background: #fff2d8; color: #a8560b; }
.badge.expired { background: #ffece6; color: #bc3d2c; }
.badge.muted { color: #5f7166; background: #eff2ed; }
.dock { position: fixed; z-index: 5; bottom: var(--window-bottom, 0px); left: 0; right: 0; padding: 18rpx 32rpx calc(18rpx + env(safe-area-inset-bottom)); background: rgba(255, 255, 255, 0.96); backdrop-filter: blur(12px); border-top: 1px solid #e5ebe2; }
.dock .actions { max-width: 560px; margin: auto; }
.search { background: #fff; border-radius: 24rpx; padding: 0 24rpx; border: 1px solid #e2e8de; gap: 14rpx; box-shadow: 0 4rpx 14rpx rgba(20, 90, 67, 0.035); }
.search input { flex: 1; height: 86rpx; }
.check { justify-content: center; height: 42rpx; width: 42rpx; border-radius: 50%; border: 1.5px solid #b9c6bb; }
.check.active { border-color: #145a43; background: #145a43; }
.empty { text-align: center; padding: 74rpx 22rpx; }
.empty .caption { display: block; margin: 12rpx 0 30rpx; }
.empty .btn { display: inline-flex; padding: 0 38rpx; }
.basket { display: block; margin: 0 auto 32rpx; width: 260rpx; height: 192rpx; }
.food-image { width: 88rpx; height: 88rpx; border-radius: 24rpx; background: #f4f6eb; display: flex; align-items: center; justify-content: center; margin-right: 22rpx; }
.food-image image { width: 66rpx; height: 66rpx; }
.pills { white-space: nowrap; }
.pill { display: inline-block; margin-right: 14rpx; padding: 13rpx 26rpx; border-radius: 40rpx; font-size: 26rpx; color: #4d6054; background: #ecefe6; font-weight: 500; }
.pill.active { background: #145a43; color: #fff; font-weight: 600; box-shadow: 0 6rpx 16rpx rgba(20, 90, 67, 0.22); }
@media (min-width: 640px) {
  .screen { padding-top: 32px; }
}
</style>
