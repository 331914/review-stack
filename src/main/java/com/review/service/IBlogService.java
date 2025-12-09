package com.review.service;

import com.review.dto.Result;
import com.review.entity.Blog;
import com.baomidou.mybatisplus.extension.service.IService;


public interface IBlogService extends IService<Blog> {

    Result queryBlogById(Long id);

    Result likeBlog(Long id);

    Result saveBlog(Blog blog);

    Result queryMyBlog(Integer current);

    Result queryHotBlog(Integer current);

    Result queryBlogLikes(Long id);

    Result queryBlogOfFollow(Long max, Integer offset);

    Result queryBlogByUserId(Integer current, Long id);
}
