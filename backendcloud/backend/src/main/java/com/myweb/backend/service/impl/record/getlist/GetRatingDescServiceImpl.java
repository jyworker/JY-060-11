package com.myweb.backend.service.impl.record.getlist;

import com.alibaba.fastjson.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.myweb.backend.mapper.UserMapper;
import com.myweb.backend.pojo.User;
import com.myweb.backend.service.impl.record.rank.RatingRankServiceImpl;
import com.myweb.backend.service.record.getlist.GetRatingDescService;
import com.myweb.backend.service.record.rank.RatingRankService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class GetRatingDescServiceImpl implements GetRatingDescService {
    @Autowired
    private UserMapper userMapper;

    @Autowired
    private RatingRankService ratingRankService;

    @Autowired
    private RatingRankServiceImpl ratingRankServiceImpl;

    @Override
    public JSONObject getRatingList() {
        Set<ZSetOperations.TypedTuple<Object>> top10 = null;
        try {
            top10 = ratingRankService.getTopN(10);
        } catch (Exception e) {
            top10 = null;
        }

        if (top10 != null && !top10.isEmpty()) {
            return buildFromRedis(top10, 0);
        }
        return getRatingListFromDB();
    }

    @Override
    public JSONObject getTop100() {
        Set<ZSetOperations.TypedTuple<Object>> top100 = null;
        try {
            top100 = ratingRankService.getTopN(100);
        } catch (Exception e) {
            top100 = null;
        }

        if (top100 != null && !top100.isEmpty()) {
            return buildFromRedis(top100, 0);
        }
        return getTop100FromDB();
    }

    @Override
    public JSONObject getUserRank(Integer userId) {
        JSONObject resp = new JSONObject();
        Long rank = null;
        Integer score = null;

        try {
            rank = ratingRankService.getUserRank(userId);
            score = ratingRankService.getUserScore(userId);
        } catch (Exception e) {
            rank = null;
            score = null;
        }

        if (rank != null) {
            resp.put("user_id", userId);
            resp.put("rank", rank);
            resp.put("rating", score);
            resp.put("source", "redis");
            return resp;
        }
        return getUserRankFromDB(userId);
    }

    @Override
    public JSONObject getRankByPage(Integer page, Integer size) {
        if (page == null || page < 1) page = 1;
        if (size == null || size < 1) size = 10;

        Set<ZSetOperations.TypedTuple<Object>> pageData = null;
        Long totalCount = null;

        try {
            pageData = ratingRankService.getRankByPage(page, size);
            totalCount = ratingRankService.getTotalCount();
        } catch (Exception e) {
            pageData = null;
            totalCount = null;
        }

        if (pageData != null) {
            int startRank = (page - 1) * size;
            JSONObject result = buildFromRedis(pageData, startRank);
            result.put("total_count", totalCount != null ? totalCount : 0);
            result.put("page", page);
            result.put("size", size);
            result.put("source", "redis");
            return result;
        }
        return getRankByPageFromDB(page, size);
    }

    private JSONObject buildFromRedis(Set<ZSetOperations.TypedTuple<Object>> tuples, int startRank) {
        List<JSONObject> items = new ArrayList<>();
        int cnt = startRank;
        for (ZSetOperations.TypedTuple<Object> tuple : tuples) {
            String member = (String) tuple.getValue();
            Double score = tuple.getScore();
            String username = ratingRankServiceImpl.parseUsername(member);
            cnt++;
            JSONObject resp = new JSONObject();
            resp.put("id", cnt - 1 - startRank);
            resp.put("rank", cnt);
            resp.put("username", username);
            resp.put("rating", score != null ? score.intValue() : 0);
            items.add(resp);
        }
        JSONObject resps = new JSONObject();
        resps.put("record", items);
        resps.put("source", "redis");
        return resps;
    }

    private JSONObject getRatingListFromDB() {
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.orderByDesc("rating");
        List<User> userList = userMapper.selectList(queryWrapper);
        List<JSONObject> items = new ArrayList<>();
        int cnt = 0;
        for (User user : userList) {
            JSONObject resp = new JSONObject();
            resp.put("id", cnt);
            resp.put("rank", cnt + 1);
            resp.put("username", user.getUsername());
            resp.put("rating", user.getRating());
            items.add(resp);
            cnt++;
            if (cnt >= 10) break;
        }
        JSONObject resps = new JSONObject();
        resps.put("record", items);
        resps.put("record_count", userMapper.selectCount(null));
        resps.put("source", "db");
        return resps;
    }

    private JSONObject getTop100FromDB() {
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.orderByDesc("rating");
        List<User> userList = userMapper.selectList(queryWrapper);
        List<JSONObject> items = new ArrayList<>();
        int cnt = 0;
        for (User user : userList) {
            JSONObject resp = new JSONObject();
            resp.put("id", cnt);
            resp.put("rank", cnt + 1);
            resp.put("username", user.getUsername());
            resp.put("rating", user.getRating());
            items.add(resp);
            cnt++;
            if (cnt >= 100) break;
        }
        JSONObject resps = new JSONObject();
        resps.put("record", items);
        resps.put("source", "db");
        return resps;
    }

    private JSONObject getUserRankFromDB(Integer userId) {
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.orderByDesc("rating");
        List<User> userList = userMapper.selectList(queryWrapper);
        long rank = 0;
        Integer rating = null;
        for (User user : userList) {
            rank++;
            if (user.getId().equals(userId)) {
                rating = user.getRating();
                break;
            }
        }
        JSONObject resp = new JSONObject();
        resp.put("user_id", userId);
        resp.put("rank", rating != null ? rank : null);
        resp.put("rating", rating);
        resp.put("source", "db");
        return resp;
    }

    private JSONObject getRankByPageFromDB(Integer page, Integer size) {
        IPage<User> userIPage = new Page<>(page, size);
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.orderByDesc("rating");
        List<User> userList = userMapper.selectPage(userIPage, queryWrapper).getRecords();
        List<JSONObject> items = new ArrayList<>();
        int startRank = (page - 1) * size;
        int cnt = startRank;
        for (User user : userList) {
            cnt++;
            JSONObject resp = new JSONObject();
            resp.put("id", cnt - 1 - startRank);
            resp.put("rank", cnt);
            resp.put("username", user.getUsername());
            resp.put("rating", user.getRating());
            items.add(resp);
        }
        JSONObject resps = new JSONObject();
        resps.put("record", items);
        resps.put("total_count", userMapper.selectCount(null));
        resps.put("page", page);
        resps.put("size", size);
        resps.put("source", "db");
        return resps;
    }
}
