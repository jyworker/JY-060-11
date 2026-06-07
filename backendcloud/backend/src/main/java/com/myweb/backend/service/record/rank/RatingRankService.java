package com.myweb.backend.service.record.rank;

import com.myweb.backend.pojo.User;

import java.util.List;
import java.util.Set;

public interface RatingRankService {
    void addOrUpdateUser(Integer userId, String username, Integer rating);

    void removeUser(Integer userId);

    Long getUserRank(Integer userId);

    Integer getUserScore(Integer userId);

    Set<org.springframework.data.redis.core.ZSetOperations.TypedTuple<Object>> getTopN(int n);

    Set<org.springframework.data.redis.core.ZSetOperations.TypedTuple<Object>> getRankByPage(int page, int size);

    Long getTotalCount();

    void rebuildFromDB();

    boolean isZSetEmpty();
}
