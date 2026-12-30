package de.guc.dto;

import java.util.Objects;

public class ResourceDto {
    private String name;
    private String memberId;
    private String owner;

    public ResourceDto(String n, String u, String o) {
        this.name = n;
        this.memberId = u;
        this.owner = o;
    }

    public String getName() {
        return this.name;
    }
    public String getMemberId(){
        return this.memberId;
    }
    public String getOwner(){
        return this.owner;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ResourceDto that = (ResourceDto) o;
        return Objects.equals(name, that.name)
            && Objects.equals(memberId, that.memberId)
            && Objects.equals(owner, that.owner);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, memberId, owner);
    }

    @Override
    public String toString() {
        return "ResourceDto{name='" + name + "', memberId='" + memberId + "', owner='" + owner + "'}";
    }
}
