package com.review.service;

import com.review.dto.Result;
import com.review.entity.Shop;
import com.baomidou.mybatisplus.extension.service.IService;

public interface IShopService extends IService<Shop> {

    Result queryById(Long id) throws InterruptedException;

    Result update(Shop shop);

    Result queryShopByType(Integer typeId, Integer current, Double x, Double y);

    Result saveShop(Shop shop);

    Result queryShopByName(String name, Integer current);
}
