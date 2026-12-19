# PlayerAnimator 第三方组件许可

本 mod 内嵌了 [KosmX/minecraftPlayerAnimator](https://github.com/KosmX/minecraftPlayerAnimator)
（PlayerAnimator）的 **Minecraft 1.12.2 Forge 非官方移植版**裁剪源码，移植由
[zsjs110110-cpu](https://github.com/zsjs110110-cpu) 完成。内嵌源码位于
`src/main/java/dev/kosmx/playerAnim/`，随本 mod 一起编译并打包进产物 jar。

## 在本仓库中的用途

- 仅保留第三人称玩家动作动画渲染所需的引用闭包；网络同步通道、独立配置入口、
  第一人称功能等本 mod 未使用的部分已剔除。
- 上游协议为 **MIT License**，版权声明随源码保留，以下为许可证原文。

## MIT License

```
MIT License

Copyright (c) 2022 KosmX
Copyright (c) 2026 Player Animator 1.12.2 port contributors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

> 1.12.2 移植版的源码与分发条款以 zsjs110110-cpu 的移植仓库 / CurseForge 页面为准；
> 如与上游 MIT 存在差异，以上游许可证和移植仓库声明中更严格的一方为准。
