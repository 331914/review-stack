package com.review.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.review.entity.ShopType;
import com.review.mapper.ShopTypeMapper;
import com.review.service.IShopTypeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

@Service
public class ShopTypeServiceImpl extends ServiceImpl<ShopTypeMapper, ShopType> implements IShopTypeService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Override
    public List<ShopType> queryTypeList() {
        String key="login:type";
        String s = stringRedisTemplate.opsForValue().get(key);
        if(StrUtil.isNotBlank(s)){
            return JSONUtil.toList(s, ShopType.class);
        }
        List<ShopType> list=this.query().orderByAsc("sort").list();
        if(list==null){
            return new ArrayList<>();
        }
        stringRedisTemplate.opsForValue().set(key,JSONUtil.toJsonStr(list));
        return list;
    }
}
