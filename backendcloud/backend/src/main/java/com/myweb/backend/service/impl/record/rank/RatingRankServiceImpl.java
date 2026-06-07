package com.myweb.backend.service.impl.record.rank;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.myweb.backend.mapper.UserMapper;
import com.myweb.backend.pojo.User;
import com.myweb.backend.service.record.rank.RatingRankService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.List;
import java.util.Set;

@Service
public class RatingRankServiceImpl implements RatingRankService {

    private static final Logger logger = LoggerFactory.getLogger(RatingRankServiceImpl.class);
    private static final String RANK_KEY = "rating:rank:zset";

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private UserMapper userMapper;

    private ZSetOperations<String, Object> zSetOperations;

    @PostConstruct
    public void init() {
        zSetOperations = redisTemplate.opsForZSet();
        if (isZSetEmpty()) {
            logger.info("Redis ZSet is empty, starting cold rebuild from DB...");
            rebuildFromDB();
        }
    }

    @Override
    public void addOrUpdateUser(Integer userId, String username, Integer rating) {
        try {
            String member = buildMember(userId, username);
            zSetOperations.add(RANK_KEY, member, rating);
        } catch (Exception e) {
            logger.error("Failed to update Redis ZSet for user: {}", userId, e);
        }
    }

    @Override
    public void removeUser(Integer userId) {
        try {
            Set<Object> members = zSetOperations.range(RANK_KEY, 0, -1);
            if (members != null) {
                for (Object member : members) {
                    if (parseUserId((String) member).equals(userId)) {
                        zSetOperations.remove(RANK_KEY, member);
                        break;
                    }
                }
            }
        } catch (Exception e) {
            logger.error("Failed to remove user from Redis ZSet: {}", userId, e);
        }
    }

    @Override
    public Long getUserRank(Integer userId) {
        try {
            Set<Object> members = zSetOperations.reverseRange(RANK_KEY, 0, -1);
            if (members != null) {
                long rank = 0;
                for (Object member : members) {
                    rank++;
                    if (parseUserId((String) member).equals(userId)) {
                        return rank;
                    }
                }
            }
        } catch (Exception e) {
            logger.error("Failed to get user rank from Redis ZSet: {}", userId, e);
        }
        return null;
    }

    @Override
    public Integer getUserScore(Integer userId) {
        try {
            Set<Object> members = zSetOperations.range(RANK_KEY, 0, -1);
            if (members != null) {
                for (Object member : members) {
                    if (parseUserId((String) member).equals(userId)) {
                        Double score = zSetOperations.score(RANK_KEY, member);
                        return score != null ? score.intValue() : null;
                    }
                }
            }
        } catch (Exception e) {
            logger.error("Failed to get user score from Redis ZSet: {}", userId, e);
        }
        return null;
    }

    @Override
    public Set<ZSetOperations.TypedTuple<Object>> getTopN(int n) {
        try {
            return zSetOperations.reverseRangeWithScores(RANK_KEY, 0, n - 1);
        } catch (Exception e) {
            logger.error("Failed to get top {} from Redis ZSet", n, e);
            return null;
        }
    }

    @Override
    public Set<ZSetOperations.TypedTuple<Object>> getRankByPage(int page, int size) {
        try {
            long start = (long) (page - 1) * size;
            long end = start + size - 1;
            return zSetOperations.reverseRangeWithScores(RANK_KEY, start, end);
        } catch (Exception e) {
            logger.error("Failed to get rank by page from Redis ZSet, page: {}, size: {}", page, size, e);
            return null;
        }
    }

    @Override
    public Long getTotalCount() {
        try {
            return zSetOperations.zCard(RANK_KEY);
        } catch (Exception e) {
            logger.error("Failed to get total count from Redis ZSet", e);
            return null;
        }
    }

    @Override
    public void rebuildFromDB() {
        try {
            QueryWrapper<User> queryWrapper = new QueryWrapper<>();
            queryWrapper.select("id", "username", "rating");
            List<User> userList = userMapper.selectList(queryWrapper);

            redisTemplate.delete(RANK_KEY);

            for (User user : userList) {
                if (user.getRating() != null) {
                    String member = buildMember(user.getId(), user.getUsername());
                    zSetOperations.add(RANK_KEY, member, user.getRating());
                }
            }
            logger.info("Redis ZSet rebuilt successfully, total users: {}", userList.size());
        } catch (Exception e) {
            logger.error("Failed to rebuild Redis ZSet from DB", e);
        }
    }

    @Override
    public boolean isZSetEmpty() {
        try {
            Long count = zSetOperations.zCard(RANK_KEY);
            return count == null || count == 0;
        } catch (Exception e) {
            logger.error("Failed to check if ZSet is empty", e);
            return true;
        }
    }

    private String buildMember(Integer userId, String username) {
        return userId + ":" + username;
    }

    private Integer parseUserId(String member) {
        try {
            return Integer.parseInt(member.split(":")[0]);
        } catch (Exception e) {
            return null;
        }
    }

    public String parseUsername(String member) {
        try {
            return member.split(":")[1];
        } catch (Exception e) {
            return null;
        }
    }
}
