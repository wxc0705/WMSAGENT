package com.warehouse.mapper;

import com.warehouse.entity.BizNotification;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface BizNotificationMapper {
    int insertIgnore(BizNotification notification);

    List<BizNotification> selectUnread(@Param("userId") Long userId,
                                       @Param("role") String role,
                                       @Param("limit") Integer limit);

    List<BizNotification> selectRecent(@Param("userId") Long userId,
                                       @Param("role") String role,
                                       @Param("limit") Integer limit);

    int countUnread(@Param("userId") Long userId,
                    @Param("role") String role);

    int markRead(@Param("id") Long id,
                 @Param("userId") Long userId,
                 @Param("role") String role);

    int markReadBatch(@Param("ids") List<Long> ids,
                      @Param("userId") Long userId,
                      @Param("role") String role);

    int markAllRead(@Param("userId") Long userId,
                    @Param("role") String role);
}
