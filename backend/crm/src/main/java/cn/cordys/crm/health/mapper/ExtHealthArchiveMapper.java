package cn.cordys.crm.health.mapper;

import cn.cordys.crm.health.domain.HealthArchive;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface ExtHealthArchiveMapper {

    List<HealthArchive> selectByKeyword(@Param("keyword") String keyword);
}
