package com.hadoop.manager.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hadoop.manager.entity.MonitorMetricsRealtime;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface MonitorMetricsRealtimeMapper extends BaseMapper<MonitorMetricsRealtime> {
    List<MonitorMetricsRealtime> selectLatestByKey(@Param("metricKey") String metricKey,
                                                   @Param("since") LocalDateTime since,
                                                   @Param("limit") int limit);
    List<MonitorMetricsRealtime> selectLatestGroupByKey(@Param("since") LocalDateTime since);
    void deleteOldRecords(@Param("before") LocalDateTime before);
    void insertBatch(@Param("list") List<MonitorMetricsRealtime> list);
}
