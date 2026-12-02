package com.lautung.lingshu.oa.auth.service.impl;

import com.lautung.lingshu.oa.auth.mapper.SysUserPostMapper;
import com.lautung.lingshu.oa.auth.service.SysUserPostService;
import com.lautung.lingshu.oa.model.system.SysUserPost;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
public class SysUserPostServiceImpl extends ServiceImpl<SysUserPostMapper, SysUserPost>
        implements SysUserPostService {

    @Override
    @Transactional
    public void replaceUserPosts(Long userId, List<Long> postIds) {
        LambdaQueryWrapper<SysUserPost> existing = new LambdaQueryWrapper<>();
        existing.eq(SysUserPost::getUserId, userId);
        remove(existing);
        for (Long postId : postIds) {
            SysUserPost relation = new SysUserPost();
            relation.setUserId(userId);
            relation.setPostId(postId);
            save(relation);
        }
    }

    @Override
    public List<Long> findUserPostIds(Long userId) {
        if (userId == null) {
            return List.of();
        }
        return list(new LambdaQueryWrapper<SysUserPost>()
                        .eq(SysUserPost::getUserId, userId)
                        .orderByAsc(SysUserPost::getId))
                .stream()
                .map(SysUserPost::getPostId)
                .filter(Objects::nonNull)
                .toList();
    }
}
