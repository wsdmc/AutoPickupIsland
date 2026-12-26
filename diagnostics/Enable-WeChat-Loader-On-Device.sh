#!/system/bin/sh
set -eu

MARKER=/data/system/mio-wechat-loader.enable

if [ "$(id -u)" != "0" ]; then
    echo "错误：请在 KernelSU / APatch / Magisk 的 root Shell 中运行本脚本。"
    exit 1
fi

missing=""
for package_name in \
    io.github.mio.autopickupisland \
    io.github.mio.fixtureloader \
    io.github.mio.collectorcarrier
do
    if ! pm path "$package_name" >/dev/null 2>&1; then
        missing="$missing $package_name"
    fi
done

if [ -n "$missing" ]; then
    echo "错误：以下组件尚未安装：$missing"
    echo "未创建启用标记，也不会重启。"
    exit 2
fi

touch "$MARKER"
chown 0:0 "$MARKER"
chmod 600 "$MARKER"
restorecon "$MARKER" >/dev/null 2>&1 || true

if [ ! -f "$MARKER" ]; then
    echo "错误：启用标记创建失败。"
    exit 3
fi

mode="$(stat -c '%a' "$MARKER" 2>/dev/null || true)"
if [ "$mode" != "600" ]; then
    echo "错误：启用标记权限异常：$mode"
    exit 4
fi

sync
echo "已启用微信页面读取，设备即将重启。"
sleep 2
reboot
