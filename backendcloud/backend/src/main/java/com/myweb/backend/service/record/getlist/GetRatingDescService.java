package com.myweb.backend.service.record.getlist;

import com.alibaba.fastjson.JSONObject;

public interface GetRatingDescService {
    JSONObject getRatingList();

    JSONObject getTop100();

    JSONObject getUserRank(Integer userId);

    JSONObject getRankByPage(Integer page, Integer size);
}
