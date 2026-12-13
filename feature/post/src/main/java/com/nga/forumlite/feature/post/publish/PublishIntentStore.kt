package com.nga.forumlite.feature.post.publish

import com.nga.forumlite.core.model.Post
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 发帖意图传递：楼层菜单"引用/回复该楼"时把目标楼层 Post 交给发帖页，
 * 用于按论坛网页版引用格式预填 BBCode 引用块（区块结构见 core/bbcode 的引用解析）。
 * 路由参数只传 fid/tid/pid——楼层内容可能很长，不进路由。
 */
@Singleton
class PublishIntentStore
    @Inject
    constructor() {
        private var source: Post? = null

        fun attach(post: Post) {
            source = post
        }

        /** 读取并清除（一次性消费） */
        fun consume(): Post? =
            source.also {
                source = null
            }
    }
