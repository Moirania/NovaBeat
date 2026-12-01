package com.novabeat.podcast

import android.app.Application

/** 第一阶段不持有全局状态；播放服务与仓库依赖在第二阶段注入。 */
class NovaBeatApplication : Application()
