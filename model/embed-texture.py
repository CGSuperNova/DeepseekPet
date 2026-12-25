#!/usr/bin/env python3
"""把 whalechan.png 以 base64 dataURI 写入 whalechan.bbmodel 的 textures[].source。

BetterModel 的 ModelTexture.toBlueprint() 要求 source 为非空且含逗号的 data URI
（如 data:image/png;base64,...），否则加载模型时会报：
    Reason: Cannot invoke "String.indexOf(int)" because the return value of
            "kr.toxicity.model.api.data.raw.ModelTexture.source()" is null

用法（可放在任意目录执行）：
    python embed-texture.py                     # 默认同目录 whalechan.bbmodel + whalechan.png
    python embed-texture.py model.bbmodel a.png # 指定模型与贴图

修改贴图后重新运行本脚本即可刷新内嵌贴图。
"""
import base64
import json
import pathlib
import struct
import sys


def png_size(data: bytes) -> tuple[int, int]:
    if data[:8] != b'\x89PNG\r\n\x1a\n':
        raise SystemExit('不是合法的 PNG 文件')
    return struct.unpack('>II', data[16:24])


def main() -> None:
    base = pathlib.Path(__file__).resolve().parent
    model_path = pathlib.Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else base / 'whalechan.bbmodel'
    png_path = pathlib.Path(sys.argv[2]).resolve() if len(sys.argv) > 2 else model_path.with_suffix('.png')

    if not png_path.exists():
        raise SystemExit('贴图不存在: ' + str(png_path))

    png_bytes = png_path.read_bytes()
    width, height = png_size(png_bytes)
    data_uri = 'data:image/png;base64,' + base64.b64encode(png_bytes).decode('ascii')
    model = json.loads(model_path.read_text(encoding='utf-8'))
    textures = model.get('textures') or []
    if not textures:
        raise SystemExit('模型里没有 textures: ' + str(model_path))

    for tex in textures:
        tex['source'] = data_uri
        # BetterModel 的 ModelTexture 还会读这些字段（模型 UV 以 512 为分辨率）
        tex['width'] = width
        tex['height'] = height
        tex['uv_width'] = width
        tex['uv_height'] = height
        # Blockbench 标准导出通常带这两个字段；缺失时 Gson 默认为 0/false，显式补 1 更稳
        tex.setdefault('frame_time', 1)
        tex.setdefault('frame_interpolate', False)

    model_path.write_text(json.dumps(model, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(f'已把 {png_path.name}（{png_path.stat().st_size} 字节，{width}x{height}）嵌入 {model_path}')


if __name__ == '__main__':
    main()
